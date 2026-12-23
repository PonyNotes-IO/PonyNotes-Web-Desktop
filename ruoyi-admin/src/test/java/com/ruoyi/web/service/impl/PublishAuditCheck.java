package com.ruoyi.web.service.impl;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.aliyun.tea.TeaException;
import com.aliyun.teaopenapi.models.OpenApiRequest;
import com.aliyun.teaopenapi.models.Params;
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
        String imageData;
        String lastUrl;

        @Override
        Result sendImage(String url)
        {
            lastUrl = url;
            return new Result(200, "{\"Code\":200,\"Msg\":\"success\",\"RequestId\":\"id\",\"Data\":"
                    + imageData + "}");
        }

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

    private static final String LINK = "https://cloud.example.org/api/publish-assets/audit/"
            + "4d86abde-7693-487e-9bc6-bb8342432598.";
    private static final String SLICE = "\"SliceDetails\":[{\"RiskLevel\":\"none\",\"StartTime\":0,\"EndTime\":2}]";
    private static final String AUDIO = "{\"RiskLevel\":\"none\"," + SLICE + "}";
    private static final String VIDEO = "{\"TaskId\":\"task-1\",\"RiskLevel\":\"none\","
            + "\"FrameResult\":{\"RiskLevel\":\"none\",\"FrameNum\":2,\"Frames\":[{\"RiskLevel\":\"none\"},{\"RiskLevel\":\"none\"}]},\"AudioResult\":" + AUDIO + "}";
    private static final String FILE = "{\"riskLevel\":\"none\",\"pageSummary\":{\"pageSum\":1,"
            + "\"textSummary\":{\"riskLevel\":\"none\"},\"imageSummary\":{\"riskLevel\":\"none\"}},"
            + "\"PageResult\":[{\"PageNum\":1,\"ImageResult\":[{\"riskLevel\":\"none\"}],"
            + "\"TextResult\":[{\"riskLevel\":\"none\"}]}]}";

    private static class AssetProvider extends ContentAuditServiceImpl
    {
        final PublishAuditController api = new PublishAuditController(this, "expected");
        String kind;
        String format;
        String service;
        String submit;
        String poll;
        String response;
        int status;
        int calls;
        boolean submitting;
        TeaException sdkError;

        @Override
        Map<String, ?> callAssetApi(Params params, OpenApiRequest request)
        {
            calls++;
            check("POST".equals(params.getMethod()) && "/".equals(params.getPathname())
                    && "RPC".equals(params.getStyle()) && "formData".equals(params.getReqBodyType())
                    && "json".equals(params.getBodyType()));
            Map<?, ?> body = (Map<?, ?>) request.getBody();
            check(service.equals(body.get("Service")));
            JSONObject args = JSON.parseObject((String) body.get("ServiceParameters"));
            if (submitting)
            {
                String ext = "text_file".equals(kind) ? "txt" : format;
                check(submit.equals(params.getAction()) && (LINK + ext).equals(args.getString("url")));
                if ("FileModeration".equals(submit))
                {
                    check(ext.equals(args.getString("docType")));
                }
            }
            else
            {
                check(poll.equals(params.getAction()) && args.size() == 1 && "task-1".equals(args.getString("taskId")));
            }
            if (sdkError != null) throw sdkError;
            return reply(status, response);
        }
    }

    private static String result(String code, String data)
    {
        return "{\"Code\":" + code + ",\"RequestId\":\"request-1\",\"Data\":" + data + "}";
    }

    private static Map<String, Object> reply(int status, String body)
    {
        Map<String, Object> response = new HashMap<>();
        response.put("statusCode", status);
        response.put("body", JSON.parse(body));
        return response;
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
        headers.add("X-Publish-Audit-Token", "expected");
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
        check(Collections.singletonMap("decision", "pass").equals(post(api, headers, BODY).getBody()));
        provider.data = "{\"labels\":\"\",\"reason\":\"{\\\"riskLevel\\\":\\\"high\\\"}\"}";
        check("{\"decision\":\"reject\",\"labels\":[\"unknown\"]}".equals(json.writeValueAsString(post(api, headers, BODY).getBody())));
        provider.calls = 0;
        provider.data = "{\"labels\":\"violence,AD\",\"reason\":\"\"}";
        provider.second = "{\"labels\":\"ad,private-label,profanity\",\"reason\":\"{\\\"riskLevel\\\":\\\"medium\\\",\\\"riskWords\\\":[\\\"secret\\\"]}\"}";
        String chunks = "{\"text\":\"" + StringUtils.repeat('x', 601) + "\"}";
        check("{\"decision\":\"reject\",\"labels\":[\"violence\",\"unknown\",\"profanity\"]}"
                .equals(json.writeValueAsString(post(api, headers, chunks).getBody())));

        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        check(post(api, headers, "image").getStatusCodeValue() == 415);
        headers.setContentType(MediaType.APPLICATION_JSON);
        String image = submit("image", "png");
        String poll = poll("video", "mp4", "");
        for (String bad : new String[] { image + BODY, image.replace("png", "PNG"), image.replace("png", "zip"),
                image.replace(".png", ".jpg"), image.replace(".png", ".png?token=secret"),
                image.replace("https:", "file:"), image.replace("cloud.", "user@cloud."),
                image.replace("/audit/", "/audit/../"), image.replace("4d86abde", "short"),
                image.replace("url\":", "url\":\"duplicate\",\"url\":"), image.replace("image", "audio"),
                image.replace("{", "{\"text\":\"note\","), image.replace("{", "{\"hasAudio\":false,"),
                image.replace("{", "{\"taskId\":\"task-1\","), image.replace("{", "{\"extra\":\"x\","),
                poll.replace("task-1", "bad\\nid"), poll.replace("task-1", ""), poll.replace("\"task-1\"", "null"),
                poll("video", "mp4", ",\"hasAudio\":\"false\""), poll("image", "png", ""),
                poll("video", "mp4", ",\"hasAudio\":false,\"hasAudio\":true"),
                "{\"kind\":\"video\",\"format\":\"mp4\"}", BODY + StringUtils.repeat(' ', 194000) })
        {
            check(post(api, headers, bad).getStatusCodeValue() == 400);
        }
        check(provider.lastUrl == null);
        provider.imageData = "{\"RiskLevel\":\"none\",\"Result\":[]}";
        check("error".equals(verdict(api, headers, image).get("decision")));
        String clean = "{\"RiskLevel\":\"none\",\"Result\":[{\"Label\":\"nonLabel\",\"RiskLevel\":\"none\"}]}";
        provider.imageData = clean;
        for (String ext : new String[] { "jpg", "jpeg", "png", "webp", "gif", "bmp", "tif", "tiff", "ico", "svg", "heic", "avif" })
        {
            Map<String, Object> response = verdict(api, headers, submit("image", ext));
            check("pass".equals(response.get("decision")) && "id".equals(response.get("requestId")));
            check((LINK + ext).equals(provider.lastUrl));
        }
        provider.imageData = clean.replace("nonLabel", "unknown");
        check("review".equals(verdict(api, headers, image).get("decision")));
        provider.imageData = clean.replace("none", "high");
        check("reject".equals(verdict(api, headers, image).get("decision")));
        provider.imageData = clean.substring(0, clean.length() - 1)
                + ",\"Ext\":{\"TextInImage\":{\"OcrResult\":[{\"Text\":\"图中文字\"}]}}}";
        check("review".equals(verdict(api, headers, image).get("decision")));
        check(provider.sent.toString().endsWith("图中文字\n"));
        provider.data = CLEAN;
        check("pass".equals(verdict(api, headers, image).get("decision")));
        checkWebpages(headers, clean);
        checkAssets(headers);
    }

    private static void checkWebpages(HttpHeaders headers, String clean) throws Exception
    {
        Provider provider = new Provider();
        set(provider, "enabled", true);
        set(provider, "accessKeyId", "unused");
        set(provider, "accessKeySecret", "unused");
        set(provider, "service", "comment_detection");
        PublishAuditController api = new PublishAuditController(provider, "expected");
        String page = "{\"kind\":\"webpage_text\",\"text\":\"note\"}";
        String frame = submit("webpage_image", "jpg");
        String ad = "{\"labels\":\"ad,AD_COMPLIANCE\",\"reason\":\"{\\\"riskLevel\\\":\\\"medium\\\"}\"}";
        provider.data = ad;
        check("pass".equals(verdict(api, headers, page).get("decision")));
        String note = BODY.replace("note", "https://www.zhihu.com/ https://blog.csdn.net/");
        check("pass".equals(verdict(api, headers, note).get("decision")));
        check("review".equals(provider.auditForPublish("上传图片 OCR", false).get("decision")));
        check(post(api, headers, page.replace("webpage_text", "webpage_image")).getStatusCodeValue() == 400);
        provider.data = ad.replace("medium", "high");
        check("reject".equals(verdict(api, headers, page).get("decision")));
        check("reject".equals(verdict(api, headers, note).get("decision")));
        provider.data = ad.replace("{\"labels", "{\"ManualTaskId\":\"manual\",\"labels");
        check("review".equals(verdict(api, headers, page).get("decision")));
        check("review".equals(verdict(api, headers, note).get("decision")));
        for (String risk : new String[] { "sexual_content", "violence", "contraband", "gambling", "drugs", "unknown" })
        {
            provider.data = ad.replace("AD_COMPLIANCE", risk);
            check(!"pass".equals(verdict(api, headers, page).get("decision")));
            check(!"pass".equals(verdict(api, headers, note).get("decision")));
        }
        provider.calls = 0;
        provider.data = ad;
        provider.second = ad.replace("AD_COMPLIANCE", "violence");
        check("reject".equals(verdict(api, headers, page.replace("note", StringUtils.repeat('x', 601))).get("decision")));
        provider.second = null;
        String banner = clean.replace("nonLabel", "ad").replace("none", "medium");
        provider.imageData = banner;
        check("pass".equals(verdict(api, headers, frame).get("decision")));
        check("review".equals(verdict(api, headers, submit("image", "jpg")).get("decision")));
        provider.imageData = banner.replace("]}", ",{\"Label\":\"violence\",\"RiskLevel\":\"high\"}]}");
        check(!"pass".equals(verdict(api, headers, frame).get("decision")));
        provider.imageData = banner.replace("]}", "] ,\"Ext\":{\"TextInImage\":{\"OcrResult\":[{\"Text\":\"推广\"}]}}}");
        check("pass".equals(verdict(api, headers, frame).get("decision")));
        provider.data = ad.replace("AD_COMPLIANCE", "contraband");
        check(!"pass".equals(verdict(api, headers, frame).get("decision")));
    }

    private static void checkAssets(HttpHeaders headers) throws Exception
    {
        AssetProvider provider = new AssetProvider();
        set(provider, "enabled", true);
        set(provider, "accessKeyId", "unused");
        set(provider, "accessKeySecret", "unused");

        provider.service = "document_detection";
        provider.submit = "FileModeration";
        provider.poll = "DescribeFileModerationResult";
        provider.kind = "file";
        String textOnly = FILE.replace(",\"imageSummary\":{\"riskLevel\":\"none\"}", "")
                .replace("\"ImageResult\":[{\"riskLevel\":\"none\"}],", "");
        for (String format : new String[] { "doc", "docx", "xls", "xlsx", "ppt", "pptx", "pps", "ppsx", "xltx",
                "xltm", "xlsb", "xlsm", "html", "txt", "csv", "pdf" })
        {
            submitAsset(provider, headers, format);
            checkPoll(provider, headers, 200, result("\"200\"", "txt".equals(format) ? textOnly : FILE), "pass", "");
        }
        checkPoll(provider, headers, 200, result("200", textOnly), "error", "");
        checkPoll(provider, headers, 200, result("200", FILE.replace("\"pageSum\":1", "\"pageSum\":2")), "error", "");
        checkPoll(provider, headers, 200, result("200", FILE.replace("\"riskLevel\":\"none\"", "\"riskLevel\":\"high\"")), "reject", "");
        provider.kind = "text_file";
        for (String format : new String[] { "md", "markdown", "csv", "tsv", "json", "xml", "log", "rtf" })
        {
            submitAsset(provider, headers, format);
            checkPoll(provider, headers, 200, result("200", textOnly), "pass", "");
        }
        checkPoll(provider, headers, 200, result("200", textOnly.replace("\"TextResult\":[{\"riskLevel\":\"none\"}]", "\"TextResult\":[]")), "error", "");
        String labelsOnly = textOnly.replace("\"TextResult\":[{\"riskLevel\":\"none\"}]",
                "\"TextResult\":[{\"Service\":\"pgc_detection\",\"Text\":\"测试\",\"Labels\":\"\"}]");
        checkPoll(provider, headers, 200, result("200", labelsOnly), "pass", "");
        checkPoll(provider, headers, 200, result("200", labelsOnly.replace("\"Labels\":\"\"", "\"Labels\":\"ad\"")), "error", "");
        checkPoll(provider, headers, 200, result("200", labelsOnly.replace(",\"Labels\":\"\"", "")), "error", "");
        checkPoll(provider, headers, 200, result("200", labelsOnly.replace("\"Labels\":\"\"", "\"Labels\":\"\",\"ManualTaskId\":\"manual\"")), "error", "");

        provider.kind = "audio";
        provider.service = "audio_media_detection";
        provider.submit = "VoiceModeration";
        provider.poll = "VoiceModerationResult";
        for (String format : new String[] { "mp3", "wav", "aac", "flac", "ogg", "m4a", "wma", "opus", "amr" })
        {
            submitAsset(provider, headers, format);
            checkPoll(provider, headers, 200, result("200", AUDIO), "pass", "");
        }
        checkPoll(provider, headers, 200, result("200", AUDIO.replace("none", "low")), "review", "");
        checkPoll(provider, headers, 200, result("200", "{\"RiskLevel\":\"none\",\"SliceDetails\":[]}"), "error", "");
        checkPoll(provider, headers, 200, result("200", AUDIO.replace("\"StartTime\":0", "\"StartTime\":3")), "error", "");
        checkPoll(provider, headers, 280, result("280", AUDIO), "pending", "");
        checkPoll(provider, headers, 200, result("288", AUDIO), "error", "");

        provider.kind = "video";
        provider.service = "videoDetection";
        provider.submit = "VideoModeration";
        provider.poll = "VideoModerationResult";
        for (String format : new String[] { "avi", "mov", "wmv", "flv", "mkv", "webm", "m4v", "3gp", "mpg", "mpeg",
                "asf", "rmvb", "rm", "ts", "mp4" })
        {
            submitAsset(provider, headers, format);
            checkPoll(provider, headers, 200, result("200", VIDEO), "pass", "");
        }
        checkPoll(provider, headers, 280, result("280", VIDEO), "pending", "");
        checkPoll(provider, headers, 288, result("\"288\"", "null"), "pending", "");
        checkPoll(provider, headers, 200, result("200", VIDEO.replace("none", "high")), "reject", "");
        String summary = "{\"TaskId\":\"task-1\",\"RiskLevel\":\"none\","
                + "\"FrameResult\":{\"Frames\":[],\"FrameNum\":0,\"RiskLevel\":\"none\"},"
                + "\"AudioResult\":{\"SliceDetails\":[],\"RiskLevel\":\"none\"}}";
        checkPoll(provider, headers, 200, result("200", summary), "pass", "");
        checkPoll(provider, headers, 200, result("200", summary.replace("\"SliceDetails\":[],", "")), "error", "");
        String silentSummary = result("200", summary.replace("\"SliceDetails\":[],", ""));
        checkPoll(provider, headers, 200, silentSummary, "pass", ",\"hasAudio\":false");
        checkPoll(provider, headers, 200, silentSummary, "error", ",\"hasAudio\":true");
        checkPoll(provider, headers, 200, silentSummary.replace("\"AudioResult\":{\"RiskLevel\":\"none\"}",
                "\"AudioResult\":{\"RiskLevel\":\"high\"}"), "error", ",\"hasAudio\":false");
        String inconsistent = summary.replace("\"SliceDetails\":[],\"RiskLevel\":\"none\"", "\"SliceDetails\":[],\"RiskLevel\":\"high\"");
        checkPoll(provider, headers, 200, result("200", inconsistent), "error", "");
        checkPoll(provider, headers, 200, result("200", inconsistent), "error", ",\"hasAudio\":false");
        String noAudio = result("200", VIDEO.replace(",\"AudioResult\":" + AUDIO, ""));
        checkPoll(provider, headers, 200, noAudio, "error", "");
        checkPoll(provider, headers, 200, noAudio, "error", ",\"hasAudio\":true");
        checkPoll(provider, headers, 200, noAudio, "pass", ",\"hasAudio\":false");
        checkPoll(provider, headers, 200, noAudio.replace("\"FrameNum\":2", "\"FrameNum\":1"), "error", ",\"hasAudio\":false");
        checkPoll(provider, headers, 200, result("200", VIDEO.replace("\"TaskId\":", "\"ManualTaskId\":\"manual\",\"TaskId\":")), "review", "");
        for (String bad : new String[] { "", "[]", result("200", VIDEO.replace("task-1", "wrong")),
                result("280", VIDEO.replace("task-1", "wrong")), result("200", VIDEO.replace("\"TaskId\":\"task-1\",", "")),
                result("200", VIDEO.replace("\"FrameNum\":2", "\"FrameNum\":0")), result("200", VIDEO).replace("request-1", "unsafe\\nid") })
        {
            checkPoll(provider, headers, 200, bad, "error", "");
        }
        checkPoll(provider, headers, 280, result("200", VIDEO), "error", "");
        checkPoll(provider, headers, 200, result("407", "{\"private\":\"secret\"}"), "error", "");
        provider.sdkError = new TeaException("secret", null);
        provider.sdkError.setCode("407");
        provider.sdkError.setData(Collections.singletonMap("RequestId", "request-sdk"));
        Map<String, Object> unsupported = verdict(provider.api, headers, poll("video", "mp4", ""));
        check("error".equals(unsupported.get("decision")) && "request-sdk".equals(unsupported.get("requestId"))
                && "审核服务不支持此文件格式".equals(unsupported.get("reason")) && !unsupported.toString().contains("secret"));
        provider.sdkError = null;
        provider.status = 503;
        provider.response = result("200", VIDEO);
        check(post(provider.api, headers, poll("video", "mp4", "")).getStatusCodeValue() == 503);
        provider.submitting = true;
        provider.status = 200;
        provider.response = result("200", "{\"TaskId\":\"secret\\nunsafe\"}");
        Map<String, Object> invalid = verdict(provider.api, headers, submit("video", "mp4"));
        check("error".equals(invalid.get("decision")) && !invalid.toString().contains("secret"));
    }

    private static String submit(String kind, String format)
    {
        String ext = "text_file".equals(kind) ? "txt" : format;
        return "{\"format\":\"" + format + "\",\"url\":\"" + LINK + ext + "\",\"kind\":\"" + kind + "\"}";
    }

    private static String poll(String kind, String format, String extra)
    {
        return "{\"taskId\":\"task-1\",\"kind\":\"" + kind + "\",\"format\":\"" + format + "\"" + extra + "}";
    }

    private static void submitAsset(AssetProvider provider, HttpHeaders headers, String format)
    {
        provider.format = format;
        provider.submitting = true;
        provider.status = 200;
        provider.response = result("200", "{\"TaskId\":\"task-1\"}");
        int before = provider.calls;
        Map<String, Object> response = verdict(provider.api, headers, submit(provider.kind, format));
        check(provider.calls == before + 1 && "pending".equals(response.get("decision")));
        check("task-1".equals(response.get("taskId")) && "request-1".equals(response.get("requestId")));
    }

    private static void checkPoll(AssetProvider provider, HttpHeaders headers, int status, String response,
            String decision, String extra)
    {
        provider.submitting = false;
        provider.status = status;
        provider.response = response;
        int before = provider.calls;
        Map<String, Object> body = verdict(provider.api, headers, poll(provider.kind, provider.format, extra));
        check(provider.calls == before + 1 && decision.equals(body.get("decision")) && "task-1".equals(body.get("taskId")));
        if ("error".equals(decision))
        {
            check(StringUtils.isNotBlank((String) body.get("reason")) && !body.toString().contains("secret"));
        }
        else
        {
            check("request-1".equals(body.get("requestId")));
            if ("reject".equals(decision) || "review".equals(decision))
            {
                check(provider.kind.equals(((List<?>) body.get("labels")).get(0)));
            }
        }
    }

    private static Map<String, Object> verdict(PublishAuditController api, HttpHeaders headers, String body)
    {
        ResponseEntity<Map<String, Object>> response = post(api, headers, body);
        check(response.getStatusCodeValue() == 200);
        return response.getBody();
    }

    private static ResponseEntity<Map<String, Object>> post(PublishAuditController api, HttpHeaders headers, String body)
    {
        return api.publishAudit(headers, new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
    }

    private static void set(ContentAuditServiceImpl provider, String name, Object value) throws Exception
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
