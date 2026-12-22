package com.ruoyi.web.controller.ponynotes;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.commons.io.IOUtils;
import org.apache.commons.io.input.BoundedInputStream;
import org.apache.commons.io.input.CountingInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.ruoyi.common.annotation.Anonymous;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.web.service.ContentAuditService;

/** 仅供 Cloud 在写入公开版本之前调用，不使用用户登录态。 */
@RestController
public class PublishAuditController
{
    private static final JsonFactory JSON = new JsonFactory();
    // 最坏情况下每个 ASCII 字符都被转义成 6 字节，再留出 JSON 结构空间。
    private static final int MAX_BODY_BYTES = ContentAuditService.MAX_PUBLISH_BYTES * 6 + 1024;

    private static final int MAX_IMAGE_BYTES = 3 * 1024 * 1024;
    private final Map<String, byte[]> pending = new ConcurrentHashMap<>();

    @Value("${FRONTEND_DOMAIN:}")
    private String site;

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
            if (MediaType.APPLICATION_OCTET_STREAM.equals(type))
            {
                byte[] bytes = IOUtils.toByteArray(new BoundedInputStream(body, MAX_IMAGE_BYTES + 1));
                if (bytes.length == 0 || bytes.length > MAX_IMAGE_BYTES)
                {
                    return ResponseEntity.badRequest().build();
                }
                if (StringUtils.isBlank(site))
                {
                    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
                }
                String id = UUID.randomUUID().toString();
                pending.put(id, bytes);
                try
                {
                    return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
                            .body(audit.auditPublishImage(site + "/s/audit/image/" + id));
                }
                finally
                {
                    pending.remove(id);
                }
            }
            if (!MediaType.APPLICATION_JSON.includes(type)
                    || (type.getCharset() != null && !StandardCharsets.UTF_8.equals(type.getCharset())))
            {
                return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).build();
            }
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
                    .body(audit.auditForPublish(readText(body)));
        }
        catch (IllegalArgumentException e)
        {
            return ResponseEntity.badRequest().build();
        }
        catch (IOException | RuntimeException e)
        {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
    }

    // 阿里云仅在同步请求期间取图；不落盘、不转发用户指定的网址。
    @Anonymous
    @GetMapping("/s/audit/image/{id}")
    public ResponseEntity<byte[]> auditImage(@PathVariable("id") String id)
    {
        byte[] bytes = pending.get(id);
        return bytes == null ? ResponseEntity.notFound().build()
                : ResponseEntity.ok().header("Cache-Control", "no-store")
                        .header("X-Content-Type-Options", "nosniff")
                        .contentType(MediaType.APPLICATION_OCTET_STREAM).body(bytes);
    }

    private static String readText(InputStream body)
    {
        CountingInputStream input = new CountingInputStream(new BoundedInputStream(body, MAX_BODY_BYTES + 1));
        try (JsonParser parser = JSON.createParser(new InputStreamReader(input, StandardCharsets.UTF_8.newDecoder())))
        {
            if (parser.nextToken() != JsonToken.START_OBJECT || !"text".equals(parser.nextFieldName())
                    || parser.nextToken() != JsonToken.VALUE_STRING)
            {
                throw new IllegalArgumentException();
            }
            String text = parser.getText();
            if (parser.nextToken() != JsonToken.END_OBJECT || parser.nextToken() != null
                    || input.getByteCount() > MAX_BODY_BYTES)
            {
                throw new IllegalArgumentException();
            }
            return text;
        }
        catch (IOException e)
        {
            throw new IllegalArgumentException();
        }
    }
}
