package com.ruoyi.web.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.xmbj.api.Urls;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.util.UUID;

/** 由签发登录凭据的 Cloud 验证当前用户，不信任请求中的用户 ID。 */
@Component
class PaymentIdentity {
    private final RestTemplate cloud;
    private final URI profile;

    PaymentIdentity(ClientHttpRequestFactory factory,
                    @Value("${ponynotes.payment.cloud-url:" + Urls.API_HOST + "}") String cloudUrl) {
        // 只能由部署环境指定签发登录凭据的 Cloud，不能根据请求头或用户输入选择。
        URI base = URI.create(cloudUrl.trim());
        if (!("https".equalsIgnoreCase(base.getScheme()) || "http".equalsIgnoreCase(base.getScheme()))
                || base.getHost() == null || base.getUserInfo() != null
                || base.getQuery() != null || base.getFragment() != null) {
            throw new IllegalArgumentException("Invalid ponynotes.payment.cloud-url");
        }
        profile = URI.create(base.toString().replaceAll("/+$", "") + "/api/user/profile");
        cloud = new RestTemplate(factory);
    }

    String userUuid(String token) {
        if (token == null || token.trim().isEmpty()) {
            throw unauthorized();
        }
        HttpHeaders headers = new HttpHeaders();
        String accessToken = token.trim();
        if (accessToken.regionMatches(true, 0, "Bearer ", 0, 7)) {
            accessToken = accessToken.substring(7).trim();
        }
        if (!accessToken.matches("[!-~]+") || "Bearer".equalsIgnoreCase(accessToken)) {
            throw unauthorized();
        }
        headers.setBearerAuth(accessToken);
        JsonNode result;
        try {
            result = cloud.exchange(profile, HttpMethod.GET,
                    new HttpEntity<>(headers), JsonNode.class).getBody();
        } catch (HttpClientErrorException e) {
            if (e.getRawStatusCode() == 401 || e.getRawStatusCode() == 403) {
                throw unauthorized();
            }
            throw unavailable();
        } catch (RestClientException e) {
            throw unavailable();
        }
        if (result == null || !result.path("code").isInt()) {
            throw unavailable();
        }
        int code = result.get("code").intValue();
        if (code == 1003 || code == 1011 || code == 1012 || code == 1024) {
            throw unauthorized();
        }
        String uuid = result.path("data").path("uuid").textValue();
        if (code != 0 || uuid == null) {
            throw unavailable();
        }
        try {
            String canonical = UUID.fromString(uuid).toString();
            if (canonical.equalsIgnoreCase(uuid)) {
                return canonical;
            }
        } catch (IllegalArgumentException e) {
            throw unavailable();
        }
        throw unavailable();
    }

    private static ServiceException unauthorized() {
        return new ServiceException("登录凭据无效，请重新登录", 401);
    }

    private static ServiceException unavailable() {
        return new ServiceException("无法验证云端账户，请稍后重试", 502);
    }
}
