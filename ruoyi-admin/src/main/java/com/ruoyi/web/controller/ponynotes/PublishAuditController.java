package com.ruoyi.web.controller.ponynotes;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.Map;

import org.apache.commons.io.input.BoundedInputStream;
import org.apache.commons.io.input.CountingInputStream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.ruoyi.common.annotation.Anonymous;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.SysConfig;
import com.ruoyi.system.service.ISysConfigService;
import com.ruoyi.web.service.ContentAuditService;
import com.ruoyi.web.service.PublishDomains;

/** 仅供 Cloud 在写入公开版本之前调用，不使用用户登录态。 */
@RestController
public class PublishAuditController
{
    private static final JsonFactory JSON = new JsonFactory().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    // 最坏情况下每个 ASCII 字符都被转义成 6 字节，再留出 JSON 结构空间。
    private static final int MAX_BODY_BYTES = ContentAuditService.MAX_PUBLISH_BYTES * 6 + 1024;

    @Autowired
    private ISysConfigService configService;

    private final ContentAuditService audit;
    private final byte[] token;

    public PublishAuditController(ContentAuditService audit, @Value("${PONYNOTES_PUBLISH_AUDIT_TOKEN:}") String token)
    {
        this.audit = audit;
        this.token = StringUtils.isBlank(token) ? null : token.getBytes(StandardCharsets.UTF_8);
    }

    @Anonymous
    @PostMapping("/internal/publish-audit")
    public ResponseEntity<Map<String, Object>> publishAudit(@RequestHeader HttpHeaders headers, InputStream body)
    {
        if (token == null)
        {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        List<String> supplied = headers.get("X-Publish-Audit-Token");
        if (supplied == null || supplied.size() != 1
                || !MessageDigest.isEqual(token, supplied.get(0).getBytes(StandardCharsets.UTF_8)))
        {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        // 不能走全局 AjaxResult 异常处理：它返回 HTTP 200 且可能记录解析失败的正文。
        try
        {
            MediaType type = headers.getContentType();
            if (!MediaType.APPLICATION_JSON.includes(type)
                    || (type.getCharset() != null && !StandardCharsets.UTF_8.equals(type.getCharset())))
            {
                return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).build();
            }
            Map<String, Object> request = readRequest(body);
            Map<String, Object> verdict;
            if ("domain_policy".equals(request.get("kind")) && request.size() == 1)
            {
                SysConfig query = new SysConfig();
                query.setConfigKey(PublishDomains.PREFIX);
                verdict = domainPolicy(configService.selectConfigList(query));
            }
            else if (request.containsKey("text"))
            {
                boolean webpage = "webpage_text".equals(request.get("kind"));
                if (request.size() != (webpage ? 2 : 1))
                {
                    return ResponseEntity.badRequest().build();
                }
                // 粘贴的网址也会进入正文审核；正文和网页都只放行单纯的普通广告。
                verdict = audit.auditForPublish((String) request.get("text"), true);
            }
            else
            {
                verdict = audit.auditPublishAsset((String) request.get("kind"), (String) request.get("format"),
                        (String) request.get("url"), (String) request.get("taskId"), (Boolean) request.get("hasAudio"));
            }
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(verdict);
        }
        catch (IllegalArgumentException e)
        {
            return ResponseEntity.badRequest().build();
        }
        catch (IOException | RuntimeException e)
        {
            Map<String, Object> failure = new LinkedHashMap<>();
            failure.put("decision", "error");
            failure.put("reason", "审核服务暂不可用，请稍后重试");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).contentType(MediaType.APPLICATION_JSON).body(failure);
        }
    }

    static Map<String, Object> domainPolicy(List<SysConfig> rows)
    {
        Set<String> trusted = new LinkedHashSet<>();
        Set<String> blocked = new LinkedHashSet<>();
        for (SysConfig row : rows)
        {
            String key = row.getConfigKey();
            if (key.startsWith(PublishDomains.TRUSTED)) trusted.addAll(PublishDomains.parse(row.getConfigValue()));
            else if (key.startsWith(PublishDomains.BLOCKED)) blocked.addAll(PublishDomains.parse(row.getConfigValue()));
        }
        Map<String, Object> policy = new LinkedHashMap<>();
        policy.put("trusted", trusted);
        policy.put("blocked", blocked);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("decision", "policy");
        result.put("domains", policy);
        return result;
    }

    private static Map<String, Object> readRequest(InputStream body)
    {
        CountingInputStream input = new CountingInputStream(new BoundedInputStream(body, MAX_BODY_BYTES + 1));
        try (JsonParser parser = JSON.createParser(new InputStreamReader(input, StandardCharsets.UTF_8.newDecoder())))
        {
            if (parser.nextToken() != JsonToken.START_OBJECT)
            {
                throw new IllegalArgumentException();
            }
            Map<String, Object> fields = new LinkedHashMap<>();
            while (parser.nextToken() == JsonToken.FIELD_NAME)
            {
                String field = parser.getCurrentName();
                JsonToken value = parser.nextToken();
                switch (field)
                {
                    case "text":
                    case "kind":
                    case "format":
                    case "url":
                    case "taskId":
                        if (value != JsonToken.VALUE_STRING) throw new IllegalArgumentException();
                        fields.put(field, parser.getText());
                        break;
                    case "hasAudio":
                        if (value != JsonToken.VALUE_TRUE && value != JsonToken.VALUE_FALSE) throw new IllegalArgumentException();
                        fields.put(field, parser.getBooleanValue());
                        break;
                    default:
                        throw new IllegalArgumentException();
                }
            }
            if (parser.currentToken() != JsonToken.END_OBJECT || parser.nextToken() != null
                    || input.getByteCount() > MAX_BODY_BYTES)
            {
                throw new IllegalArgumentException();
            }
            return fields;
        }
        catch (IOException e)
        {
            throw new IllegalArgumentException();
        }
    }
}
