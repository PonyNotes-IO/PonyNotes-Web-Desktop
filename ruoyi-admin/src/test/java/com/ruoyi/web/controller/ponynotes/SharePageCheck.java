package com.ruoyi.web.controller.ponynotes;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

import com.ruoyi.system.domain.SysConfig;
import com.ruoyi.web.service.PublishDomains;
import com.ruoyi.xmbj.mapper.PublishedNoteMapper;

/** Run main against the Spring classes without connecting to a database. */
public class SharePageCheck
{
    public static void main(String[] args) throws Exception
    {
        SysConfig group = new SysConfig();
        group.setConfigKey("publish.links.trusted.dev");
        group.setConfigValue("Blog.CSDN.NET，github.com blog.csdn.net");
        if (PublishDomains.validate(group) != null || !PublishDomains.parse(group.getConfigValue()).equals(
                java.util.Set.of("blog.csdn.net", "github.com")) || !PublishDomains.parse("-").isEmpty())
            throw new AssertionError("Invalid domain grouping");
        for (String bad : new String[]{"*.example.org", "https://example.org", "example.org:80", "example.org/path", "127.0.0.1"})
        {
            group.setConfigValue(bad);
            if (PublishDomains.validate(group) == null) throw new AssertionError(bad);
        }
        String workspace = "11111111-1111-1111-1111-111111111111";
        String view = "22222222-2222-2222-2222-222222222222";
        String assetId = "33333333-3333-3333-3333-333333333333";
        Map<String, Object> row = new HashMap<>();
        row.put("publish_name", "{{PAYLOAD}} <!--");
        row.put("view_layout", "1");
        row.put("audited_database", "{\"views\":[]}");
        row.put("blob_b64", "cHJpdmF0ZV9yYXc=");
        row.put("publisher_name", "小马作者 </script>");
        row.put("publisher_avatar", "https://cloud.example/api/file_storage/avatar.png");
        row.put("created_at", "2026-12-22");
        Map<String, Object> file = new HashMap<>();
        file.put("format", "pdf");
        file.put("data", Base64.getEncoder().encodeToString("%PDF-1.7".getBytes(StandardCharsets.UTF_8)));
        AtomicBoolean withdrawn = new AtomicBoolean();
        PublishedNoteMapper mapper = (PublishedNoteMapper) Proxy.newProxyInstance(
                PublishedNoteMapper.class.getClassLoader(), new Class<?>[] {PublishedNoteMapper.class},
                (proxy, method, values) -> {
                    if ("selectPublicShareView".equals(method.getName())) return row;
                    if ("selectPublicShareAsset".equals(method.getName())) {
                        return !withdrawn.get() && assetId.equals(values[2]) ? file : null;
                    }
                    throw new AssertionError(method);
                });
        SharePageController controller = new SharePageController();
        Field mapperField = SharePageController.class.getDeclaredField("publishedNoteMapper");
        mapperField.setAccessible(true);
        mapperField.set(controller, mapper);

        String html = controller.view(workspace, view).getBody();
        check(html.contains("\"database\""));
        check(html.contains("/api/publish-assets/public/" + workspace + "/" + view + "/"));
        check(html.contains("&#123;&#123;PAYLOAD}} &lt;!--"));
        check(html.contains("{{PAYLOAD}} \\u003c!--"));
        check(!html.contains("cHJpdmF0ZV9yYXc="));
        check(html.contains("小马作者 \\u003c/script>"));
        check(html.contains("https://cloud.example/api/file_storage/avatar.png"));
        for (String privateUrl : new String[] {"file:///private.png", "javascript:privateAvatar()",
                "https://user:private-avatar@cloud.example/avatar.png",
                "https://cloud.example/avatar.png?private-token=1"})
        {
            row.put("publisher_avatar", privateUrl);
            check(!controller.view(workspace, view).getBody().contains(privateUrl));
        }
        row.put("view_layout", "0");
        row.put("audited_databases", "{\"embedded\":{\"views\":[]}}");
        row.put("audited_images", "{\"blocks\":{\"pic\":[0]},\"pictures\":[\"" + assetId + "\"]}");
        row.put("audited_asset_blocks", "{\"a\":{\"id\":\"" + assetId + "\",\"kind\":\"other\",\"format\":\"zip\",\"name\":\"</script>.zip\"}}");
        html = controller.view(workspace, view).getBody();
        check(html.contains("/api/publish-assets/public/" + workspace + "/" + view + "/"));
        check(html.contains("/s/" + workspace + "/" + view + "/asset/"));
        check(html.contains("\"auditedDatabases\":\"{\\\"embedded\\\":{\\\"views\\\":[]}}\""));
        check(html.contains(assetId) && !html.contains("</script>.zip"));
        row.put("unpublished_at", "2026-01-01");
        ResponseEntity<String> gone = controller.view(workspace, view);
        check(gone.getStatusCodeValue() == 410 && !gone.getBody().contains(assetId));
        check(!gone.getBody().contains("小马作者"));
        ResponseEntity<ByteArrayResource> pdf = controller.asset(workspace, view, assetId);
        check(pdf.getStatusCodeValue() == 200);
        check("attachment.pdf".equals(pdf.getHeaders().getContentDisposition().getFilename()));
        check("nosniff".equals(pdf.getHeaders().getFirst("X-Content-Type-Options")));
        check("no-store".equals(pdf.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL)));
        check("%PDF-1.7".equals(new String(pdf.getBody().getByteArray(), StandardCharsets.UTF_8)));
        file.put("format", "mp4");
        check("video/mp4".equals(controller.asset(workspace, view, assetId).getHeaders().getFirst(HttpHeaders.CONTENT_TYPE)));
        file.put("format", "wav");
        check("audio/wav".equals(controller.asset(workspace, view, assetId).getHeaders().getFirst(HttpHeaders.CONTENT_TYPE)));
        check(controller.asset(workspace, view, "invalid").getStatusCodeValue() == 404);
        withdrawn.set(true);
        check(controller.asset(workspace, view, assetId).getStatusCodeValue() == 404);
    }

    private static void check(boolean condition)
    {
        if (!condition) throw new AssertionError();
    }
}
