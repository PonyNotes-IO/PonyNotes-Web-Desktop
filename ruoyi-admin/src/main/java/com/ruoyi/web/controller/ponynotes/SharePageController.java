package com.ruoyi.web.controller.ponynotes;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.alibaba.fastjson.JSONObject;
import com.ruoyi.common.annotation.Anonymous;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.xmbj.mapper.PublishedNoteMapper;

/**
 * 公开分享页：把「分享链接」变成任何浏览器都能直接读的只读页面。
 *
 * <p>背景：官网 {@code /share} 页只做「尝试唤起 App，唤不起就引导下载」，
 * 浏览器里始终看不到正文（见部署文档分享链接一节）。这里补一个真正的网页阅读入口。
 *
 * <p>实现分工刻意做得很薄：
 * <ul>
 *   <li>Java 只负责查快照、判撤回、把 blob 塞进页面；</li>
 *   <li>解密 Yjs 二进制与渲染成 HTML 全部交给浏览器里的官方 {@code yjs} 库。
 *       在服务端用 Java 重新实现一遍 Yjs 编解码既难保证与客户端一致，也容易踩版本差异。</li>
 * </ul>
 *
 * <p>安全约定：
 * <ul>
 *   <li>{@code unpublished_at} 非空的记录一律不返回正文，撤回即时生效；</li>
 *   <li>不输出分享人 uid、手机号、邮箱与审核结论——这是匿名可访问的页面；</li>
 *   <li>响应带 {@code X-Robots-Tag: noindex}，避免被搜索引擎收录；</li>
 *   <li>不缓存，避免撤回后仍能被 CDN / 浏览器缓存命中。</li>
 * </ul>
 */
@Anonymous
@RestController
@RequestMapping("/s")
public class SharePageController
{
    private static final Logger log = LoggerFactory.getLogger(SharePageController.class);

    /** uuid 形状校验，挡住明显非法的路径参数，避免把异常抛进 SQL 转换 */
    private static final Pattern UUID_RE = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private static final String TEMPLATE_PATH = "share/view.html";

    /** 模板只读一次，几十 KB，常驻内存比每次读流更好 */
    private static volatile String templateCache;

    @Autowired
    private PublishedNoteMapper publishedNoteMapper;

    @GetMapping("/{workspaceId}/{viewId}")
    public ResponseEntity<String> view(@PathVariable("workspaceId") String workspaceId,
                                       @PathVariable("viewId") String viewId)
    {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8));
        headers.setCacheControl(CacheControl.noStore());
        headers.add("X-Robots-Tag", "noindex, nofollow");

        if (!UUID_RE.matcher(workspaceId).matches() || !UUID_RE.matcher(viewId).matches())
        {
            return new ResponseEntity<>(renderState("链接格式不对",
                    "这个分享地址不完整，请让分享人重新复制一次。"), headers, org.springframework.http.HttpStatus.NOT_FOUND);
        }

        JSONObject payload = new JSONObject();
        try
        {
            Map<String, Object> row = publishedNoteMapper.selectPublicShareView(workspaceId, viewId);
            if (row == null)
            {
                return new ResponseEntity<>(renderState("链接不存在",
                        "这篇笔记可能已被取消分享。"), headers, org.springframework.http.HttpStatus.NOT_FOUND);
            }

            // 撤回判定必须在这里做：blob 还在库里，只是不该再给读者看
            String unpublishedAt = str(row.get("unpublished_at"));
            if (StringUtils.isNotEmpty(unpublishedAt))
            {
                return new ResponseEntity<>(renderState("链接已撤回",
                        "分享人已收回这篇笔记，链接不再有效。"), headers, org.springframework.http.HttpStatus.GONE);
            }

            String title = str(row.get("publish_name"));
            payload.put("ok", true);
            payload.put("name", title);
            payload.put("workspace", str(row.get("workspace_name")));
            payload.put("createdAt", str(row.get("created_at")));
            payload.put("publisherName", str(row.get("publisher_name")));
            payload.put("publisherAvatar", publicAvatarUrl(str(row.get("publisher_avatar"))));
            payload.put("publicAssetBase", "/api/publish-assets/public/" + workspaceId + "/" + viewId + "/");
            String layout = str(row.get("view_layout"));
            if ("1".equals(layout) || "2".equals(layout) || "3".equals(layout))
            {
                payload.put("database", str(row.get("audited_database")));
            }
            else
            {
                payload.put("auditedImages", str(row.get("audited_images")));
                payload.put("unverifiedHosts", str(row.get("unverified_hosts")));
                payload.put("assetBlocks", str(row.get("audited_asset_blocks")));
                payload.put("assetBase", "/s/" + workspaceId + "/" + viewId + "/asset/");
                payload.put("auditedDatabases", str(row.get("audited_databases")));
                payload.put("blobB64", normalizeBase64(str(row.get("blob_b64"))));
            }

            String escapedTitle = escapeHtml(StringUtils.isEmpty(title) ? "未命名笔记" : title)
                    .replace("{", "&#123;");
            String html = loadTemplate().replace("{{TITLE}}", escapedTitle)
                    .replace("{{PAYLOAD}}", escapeJson(payload.toJSONString()));
            return new ResponseEntity<>(html, headers, org.springframework.http.HttpStatus.OK);
        }
        catch (Exception e)
        {
            log.error("渲染分享页失败 workspace={} view={}", workspaceId, viewId, e);
            return new ResponseEntity<>(renderState("页面暂时打不开",
                    "服务端出了点问题，请稍后再试。"), headers, org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/{workspaceId}/{viewId}/asset/{assetId}")
    public ResponseEntity<ByteArrayResource> asset(@PathVariable("workspaceId") String workspaceId,
                                                    @PathVariable("viewId") String viewId,
                                                    @PathVariable("assetId") String assetId)
    {
        if (!UUID_RE.matcher(workspaceId).matches() || !UUID_RE.matcher(viewId).matches()
                || !UUID_RE.matcher(assetId).matches())
        {
            return ResponseEntity.notFound().build();
        }
        Map<String, Object> asset = publishedNoteMapper.selectPublicShareAsset(workspaceId, viewId, assetId);
        if (asset == null || StringUtils.isEmpty(str(asset.get("data"))))
        {
            return ResponseEntity.notFound().build();
        }
        String format = str(asset.get("format"));
        String mediaType;
        switch (format)
        {
            case "mp4": mediaType = "video/mp4"; break;
            case "mp3": mediaType = "audio/mpeg"; break;
            case "wav": mediaType = "audio/wav"; break;
            case "pdf": case "docx": case "xlsx": case "pptx": case "txt": case "csv":
                mediaType = null; break;
            default: return ResponseEntity.notFound().build();
        }
        final byte[] bytes;
        try
        {
            bytes = Base64.getDecoder().decode(str(asset.get("data")));
        }
        catch (IllegalArgumentException e)
        {
            return ResponseEntity.notFound().build();
        }
        ResponseEntity.BodyBuilder response = ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header("X-Robots-Tag", "noindex, nofollow");
        if (mediaType == null)
        {
            response.contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.builder("attachment")
                            .filename("attachment." + format).build().toString());
        }
        else
        {
            response.contentType(MediaType.parseMediaType(mediaType));
        }
        return response.body(new ByteArrayResource(bytes));
    }

    /**
     * 取模板。类路径读不到时返回一个最小可用的错误页，避免抛 500 白屏。
     */
    private String loadTemplate()
    {
        String cached = templateCache;
        if (cached != null)
        {
            return cached;
        }
        synchronized (SharePageController.class)
        {
            if (templateCache != null)
            {
                return templateCache;
            }
            try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(TEMPLATE_PATH))
            {
                if (in == null)
                {
                    log.error("分享页模板缺失: {}", TEMPLATE_PATH);
                    return minimalTemplate();
                }
                StringBuilder sb = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)))
                {
                    String line;
                    while ((line = reader.readLine()) != null)
                    {
                        sb.append(line).append('\n');
                    }
                }
                templateCache = sb.toString();
                return templateCache;
            }
            catch (Exception e)
            {
                log.error("读取分享页模板失败", e);
                return minimalTemplate();
            }
        }
    }

    /**
     * PostgreSQL 的 encode(blob,'base64') 每 76 字符插一个换行，
     * 浏览器 atob 容忍不了，统一解掉换行、按标准字母表重编一次。
     */
    private String normalizeBase64(String mimeBase64)
    {
        if (StringUtils.isEmpty(mimeBase64))
        {
            return "";
        }
        try
        {
            return Base64.getEncoder().encodeToString(Base64.getMimeDecoder().decode(mimeBase64));
        }
        catch (IllegalArgumentException e)
        {
            log.warn("分享快照 base64 解码失败", e);
            return "";
        }
    }

    /**
     * 把 JSON 安全地嵌进 {@code <script type="application/json">}。
     * 对 {@code <} 使用 JSON Unicode 转义，避免提前关闭脚本标签或进入注释状态。
     */
    private String escapeJson(String json)
    {
        return json.replace("<", "\\u003c");
    }

    private String escapeHtml(String s)
    {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private String str(Object v)
    {
        return v == null ? "" : String.valueOf(v);
    }

    private String publicAvatarUrl(String value)
    {
        // Never put a local path or a possibly signed/private URL into public HTML.
        try
        {
            URI uri = URI.create(value.trim());
            String scheme = uri.getScheme();
            if (("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
                    && uri.getHost() != null && uri.getRawUserInfo() == null
                    && uri.getRawQuery() == null && uri.getRawFragment() == null)
            {
                return uri.toASCIIString();
            }
        }
        catch (IllegalArgumentException ignored)
        {
            // An unavailable avatar must not make the document unavailable.
        }
        return "";
    }

    /**
     * 不可用状态（不存在 / 已撤回 / 出错）直接返回一个独立小页面，
     * 不注入模板，避免把空 blob 送进渲染器。
     */
    private String renderState(String title, String desc)
    {
        Map<String, String> kv = new LinkedHashMap<>();
        kv.put("title", escapeHtml(title));
        kv.put("desc", escapeHtml(desc));
        return "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<meta name=\"robots\" content=\"noindex,nofollow\">"
                + "<title>" + kv.get("title") + " · 小马笔记</title>"
                + "<style>body{margin:0;font-family:-apple-system,BlinkMacSystemFont,'PingFang SC',"
                + "'Microsoft YaHei',sans-serif;color:#1f2328;display:flex;align-items:center;"
                + "justify-content:center;min-height:100vh;background:#fff}"
                + ".b{max-width:460px;padding:0 24px;text-align:center}"
                + ".i{font-size:36px;margin-bottom:16px}h1{font-size:19px;margin:0 0 10px;font-weight:650}"
                + "p{margin:0;color:#57606a;font-size:14px;line-height:1.7}"
                + ".m{margin-top:26px;font-size:12px;color:#8c959f}</style></head><body><div class=\"b\">"
                + "<div class=\"i\">🔒</div><h1>" + kv.get("title") + "</h1><p>" + kv.get("desc") + "</p>"
                + "<div class=\"m\">小马笔记</div></div></body></html>";
    }

    private String minimalTemplate()
    {
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>{{TITLE}}</title></head>"
                + "<body><h1>{{TITLE}}</h1><p>页面模板缺失，请联系管理员。</p>"
                + "<script id=\"payload\" type=\"application/json\">{{PAYLOAD}}</script></body></html>";
    }
}
