package com.ruoyi.web.service.impl;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.web.controller.ponynotes.PublishAuditController;
import com.ruoyi.xmbj.util.Acs3HttpClient.Result;

/** 直接运行 main，验证发布前审核；不访问网络或数据库。 */
public class PublishAuditCheck
{
    private static final String CLEAN = "{\"Labels\":\"\",\"Reason\":\"\"}";
    private static final String BODY = "{\"text\":\"note\"}";

    private static class Provider extends ContentAuditServiceImpl
    {
        final StringBuilder sent = new StringBuilder();
        int calls;
        String data = CLEAN;
        String second;

        @Override
        Result send(String content)
        {
            check(content.length() <= 600 && StandardCharsets.UTF_8.newEncoder().canEncode(content));
            sent.append(content);
            calls++;
            if (data == null && calls == 2) return new Result(503, "");
            return new Result(200, "{\"Code\":200,\"Message\":\"OK\",\"RequestId\":\"id\",\"Data\":"
                    + (calls == 2 && second != null ? second : data == null ? CLEAN : data) + "}");
        }
    }

    public static void main(String[] args) throws Exception
    {
        Provider provider = new Provider();
        PublishAuditController api = new PublishAuditController(provider, "expected");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        check(post(api, headers, BODY).getStatusCodeValue() == 403);
        headers.set("X-Publish-Audit-Token", "other");
        check(post(api, headers, BODY).getStatusCodeValue() == 403);
        headers.set("X-Publish-Audit-Token", "expected");
        check(post(new PublishAuditController(provider, ""), headers, BODY).getStatusCodeValue() == 503);
        check(post(api, headers, BODY).getStatusCodeValue() == 503);
        check("mock".equals(provider.audit("note").getProvider()));
        set(provider, "enabled", true);
        check(post(api, headers, BODY).getStatusCodeValue() == 503);
        set(provider, "accessKeyId", "unused");
        set(provider, "accessKeySecret", "unused");
        set(provider, "service", "comment_detection");

        for (String bad : new String[] { "", "{}", "{\"text\":1}", BODY + BODY, "{\"text\":\" \",\"text\":\"x\"}",
                "{\"text\":\" \\n\"}", "{\"text\":\"a\\ud800\"}", "{\"text\":\"" + StringUtils.repeat('中', 10667) + "\"}" })
        {
            check(post(api, headers, bad).getStatusCodeValue() == 400);
        }
        check(provider.calls == 0);
        String text = StringUtils.repeat('a', 599) + "\uD840\uDC00\n \"" + StringUtils.repeat('x', 31394);
        String body = new ObjectMapper().writeValueAsString(Collections.singletonMap("text", text));
        check(Collections.singletonMap("decision", "pass").equals(post(api, headers, body).getBody()));
        check(provider.calls == 54 && text.contentEquals(provider.sent));
        provider.calls = 0;
        provider.data = null;
        check(post(api, headers, body).getStatusCodeValue() == 503 && provider.calls == 2);

        for (String bad : new String[] { "{}", "{\"labels\":\"\"}", "{\"labels\":null,\"reason\":\"\"}",
                "{\"labels\":\"nonLabel\",\"reason\":\"bad\"}", "{\"labels\":\"\",\"reason\":\"{}\"}",
                "{\"labels\":\"ad\",\"labels\":\"\",\"reason\":\"\"}" })
        {
            provider.data = bad;
            check(post(api, headers, BODY).getStatusCodeValue() == 503);
        }
        provider.data = "{\"labels\":\"ad\",\"reason\":\"{\\\"riskLevel\\\":\\\"medium\\\"}\"}";
        ObjectMapper json = new ObjectMapper();
        check("{\"decision\":\"review\",\"labels\":[\"ad\"]}".equals(json.writeValueAsString(post(api, headers, BODY).getBody())));
        provider.data = "{\"labels\":\"\",\"reason\":\"{\\\"riskLevel\\\":\\\"high\\\"}\"}";
        check("{\"decision\":\"reject\",\"labels\":[\"unknown\"]}".equals(json.writeValueAsString(post(api, headers, BODY).getBody())));
        provider.calls = 0;
        provider.data = "{\"labels\":\"violence,AD\",\"reason\":\"\"}";
        provider.second = "{\"labels\":\"ad,private-label,profanity\",\"reason\":\"{\\\"riskLevel\\\":\\\"medium\\\",\\\"riskWords\\\":[\\\"secret\\\"]}\"}";
        String chunks = "{\"text\":\"" + StringUtils.repeat('x', 601) + "\"}";
        check("{\"decision\":\"reject\",\"labels\":[\"violence\",\"ad\",\"unknown\",\"profanity\"]}"
                .equals(json.writeValueAsString(post(api, headers, chunks).getBody())));
    }

    private static ResponseEntity<Map<String, Object>> post(PublishAuditController api, HttpHeaders headers, String body)
    {
        return api.publishAudit(headers, new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
    }

    private static void set(Provider provider, String name, Object value) throws Exception
    {
        Field field = ContentAuditServiceImpl.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(provider, value);
    }

    private static void check(boolean ok)
    {
        if (!ok) throw new AssertionError();
    }
}
