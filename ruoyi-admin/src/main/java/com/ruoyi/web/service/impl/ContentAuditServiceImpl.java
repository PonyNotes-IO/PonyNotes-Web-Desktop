package com.ruoyi.web.service.impl;

import java.io.IOException;
import java.net.URI;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.aliyun.tea.TeaException;
import com.aliyun.teaopenapi.Client;
import com.aliyun.teaopenapi.models.Config;
import com.aliyun.teaopenapi.models.OpenApiRequest;
import com.aliyun.teaopenapi.models.Params;
import com.aliyun.teautil.models.RuntimeOptions;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.web.service.ContentAuditService;
import com.ruoyi.xmbj.domain.AuditResult;
import com.ruoyi.xmbj.util.Acs3HttpClient;

/**
 * 阿里云内容安全 <b>2.0</b>（TextModeration / 2022-03-02）审核实现。
 *
 * <p>不引 {@code green20220302} SDK：它依赖 tea-openapi 0.3.10，而项目根 pom 把
 * tea-openapi 钉在 0.2.5（docmind 依赖它），直接引会打架。
 * 也不走 {@code aliyun-java-sdk-core} 的 CommonRequest：该版本只有 V1/V2 签名器，
 * 而 green-cip 网关只认 V3（ACS3-HMAC-SHA256），实测会返回
 * {@code HTTP 400 Timestamp is mandatory for this action}。
 * 因此由 {@link Acs3HttpClient} 用 JDK 原生能力完成签名与请求，零新增依赖。
 *
 * <p>2.0 单次 content 上限 600 字符。后台手动审核按预算抽样，发布前审核必须覆盖全文。
 *
 * <p>风险分级（与产品约定一致）：
 * <ul>
 *   <li>涉政/暴恐/色情/违禁/辱骂/宗教/网暴 → high，自动下架并通知作者</li>
 *   <li>广告/垃圾/无意义/负面 → medium，只标记进人工复核</li>
 *   <li>未知标签 → medium（不放过，也不误删）</li>
 *   <li>接口异常 → review，绝不判为通过</li>
 * </ul>
 */
@Service
public class ContentAuditServiceImpl implements ContentAuditService
{
    private static final Logger log = LoggerFactory.getLogger(ContentAuditServiceImpl.class);

    private static final String PROVIDER_ALIYUN = "aliyun";

    private static final String PROVIDER_MOCK = "mock";

    /** 内容安全 2.0 TextModeration 固定规格 */
    private static final String API_VERSION = "2022-03-02";

    private static final String API_ACTION = "TextModeration";

    private static final String API_URI = "/green/2022-03-02/text/moderation";

    private static final int MAX_ASSET_RESULT_BYTES = 2 * 1024 * 1024;

    private static final Pattern ASSET_PATH = Pattern.compile("/api/publish-assets/audit/"
            + "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.[a-z0-9]+");
    private static final Pattern PROVIDER_ID = Pattern.compile("[A-Za-z0-9._-]{1,256}");

    /** 阿里云 2.0 对单次 content 的硬限制 */
    private static final int MAX_CONTENT_CHARS = 600;

    private static final ObjectReader PUBLISH_JSON = new ObjectMapper().reader()
            .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY, DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    /** 命中即判高危、需要立即下架的标签 */
    private static final Set<String> HIGH_LABELS = new LinkedHashSet<>(Arrays.asList(
            "political_content", "violence", "sexual_content", "contraband",
            "profanity", "religion", "cyberbullying"));

    /** 只标记不删除的标签 */
    private static final Set<String> MARK_ONLY_LABELS = new LinkedHashSet<>(Arrays.asList(
            "ad", "ad_compliance", "nonsense", "negative_content", "c_customized"));

    /** 风险等级由低到高 */
    private static final List<String> LEVELS = Arrays.asList("none", "low", "medium", "high");

    /** 本地模拟模式下的违规关键词，仅用于联调 */
    private static final String[] MOCK_BAD_WORDS = {
            "赌博", "博彩", "色情", "代开发票", "办证", "枪支", "毒品", "诈骗", "洗钱", "传销", "翻墙"
    };

    @Value("${aliyun.content-audit.enabled:true}")
    private boolean enabled;

    @Value("${aliyun.content-audit.access-key-id:}")
    private String accessKeyId;

    @Value("${aliyun.content-audit.access-key-secret:}")
    private String accessKeySecret;

    @Value("${aliyun.content-audit.region:cn-shanghai}")
    private String region;

    /** 2.0 接入域名，留空则按 region 推导；内网调用可填 green-cip-vpc.<region>.aliyuncs.com */
    @Value("${aliyun.content-audit.endpoint:}")
    private String endpoint;

    /** 审核服务场景：comment_detection / pgc_detection / chat_detection / nickname_detection */
    @Value("${aliyun.content-audit.service:comment_detection}")
    private String service;

    /** 单篇笔记最多送审多少段（每段 600 字），用于控制调用成本 */
    @Value("${aliyun.content-audit.max-calls:5}")
    private int maxCalls;

    @Value("${aliyun.content-audit.connect-timeout:3000}")
    private int connectTimeout;

    @Value("${aliyun.content-audit.read-timeout:8000}")
    private int readTimeout;

    /**
     * 启动时打印审核通道状态：AK 没注入到环境变量时容易静默降级成本地模拟，
     * 这里显式告警一次，避免线上以为在调真实审核其实只是关键词匹配。
     */
    @javax.annotation.PostConstruct
    public void logProvider()
    {
        if (!enabled)
        {
            log.warn("内容安全审核已关闭（aliyun.content-audit.enabled=false），发布前审核不可用");
        }
        else if (!isRealProvider())
        {
            log.warn("内容安全 2.0 未配置 AK，后台手动审核降级为本地关键词模拟，发布前审核不可用；"
                    + "生产需注入环境变量 ALIYUN_CONTENT_AUDIT_AK / ALIYUN_CONTENT_AUDIT_SK");
        }
        else
        {
            log.info("内容安全 2.0 已启用，region={}, service={}, endpoint={}", region, service,
                    org.springframework.util.StringUtils.hasText(endpoint) ? endpoint : "(按 region 推导)");
        }
    }

    @Override
    public boolean isRealProvider()
    {
        return enabled && StringUtils.isNotEmpty(accessKeyId) && StringUtils.isNotEmpty(accessKeySecret);
    }

    @Override
    public Map<String, Object> auditForPublish(String text, boolean allowOrdinaryAds) throws IOException
    {
        try
        {
            if (StringUtils.isBlank(text) || text.length() > MAX_PUBLISH_BYTES
                    || StandardCharsets.UTF_8.newEncoder().encode(CharBuffer.wrap(text)).remaining() > MAX_PUBLISH_BYTES)
            {
                throw new IllegalArgumentException();
            }
        }
        catch (CharacterCodingException e)
        {
            // JSON 转义可以带入孤立代理项，不能替换成问号后送审。
            throw new IllegalArgumentException();
        }
        if (!isRealProvider() || StringUtils.isAnyBlank(accessKeyId, accessKeySecret, service))
        {
            throw new IOException("发布前审核不可用");
        }

        // 与后台抽样审核隔离：不裁剪、不跳段、不留存正文或响应，任一段失败即中止。
        String worst = "none";
        Set<String> categories = new LinkedHashSet<>();
        for (int start = 0; start < text.length(); )
        {
            int end = safeCut(text, start + MAX_CONTENT_CHARS);
            worst = higher(worst, publishLevel(send(text.substring(start, end)), categories, allowOrdinaryAds));
            start = end;
        }
        Map<String, Object> verdict = new LinkedHashMap<>();
        verdict.put("decision", "high".equals(worst) ? "reject" : suggestionOf(worst));
        if (!"none".equals(worst))
        {
            verdict.put("labels", categories);
        }
        return verdict;
    }

    private static boolean ordinaryAd(String label)
    {
        return "ad".equalsIgnoreCase(label) || "ad_compliance".equalsIgnoreCase(label);
    }

    private void auditPublishImage(String imageUrl, Map<String, Object> verdict, boolean webpage) throws IOException
    {
        Acs3HttpClient.Result response = sendImage(imageUrl);
        if (response.getStatus() >= 400 && response.getStatus() < 500)
        {
            throw providerFailure(response.getStatus());
        }
        if (response.getStatus() != 200 || StringUtils.isBlank(response.getBody()))
        {
            throw new AuditFailure("图片审核请求失败");
        }
        JsonNode root = PUBLISH_JSON.readTree(response.getBody());
        requireRequestId(root, verdict);
        if (root.path("Code").isInt() && root.path("Code").intValue() != 200)
        {
            throw providerFailure(root.path("Code").intValue());
        }
        JsonNode data = root.path("Data");
        JsonNode results = data.path("Result");
        String risk = data.path("RiskLevel").textValue();
        if (!root.path("Code").isInt() || !"success".equals(root.path("Msg").textValue())
                || !LEVELS.contains(risk) || !results.isArray() || results.size() == 0)
        {
            throw new AuditFailure("图片审核响应不完整");
        }
        boolean clean = !hasManualAssetReview(data);
        boolean hasAd = false;
        for (JsonNode result : results)
        {
            String label = result.path("Label").textValue();
            String level = result.path("RiskLevel").textValue();
            boolean ad = webpage && ordinaryAd(label) && LEVELS.contains(level) && !"high".equals(level);
            hasAd |= ad;
            clean &= !hasManualAssetReview(result) && (ad || ("nonLabel".equals(label) && "none".equals(level)));
        }
        clean &= "none".equals(risk) || (hasAd && !"high".equals(risk));
        // 图片模型可能放过纯文字广告，识别出的文字沿用正文的逐段审核。
        JsonNode lines = data.path("Ext").path("TextInImage").path("OcrResult");
        if (clean && !lines.isMissingNode() && !lines.isNull())
        {
            if (!lines.isArray())
            {
                throw new AuditFailure("图片文字识别结果异常");
            }
            StringBuilder text = new StringBuilder();
            for (JsonNode line : lines)
            {
                if (!line.path("Text").isTextual())
                {
                    throw new AuditFailure("图片文字识别结果异常");
                }
                text.append(line.path("Text").textValue()).append('\n');
            }
            if (StringUtils.isNotBlank(text))
            {
                clean = "pass".equals(auditForPublish(text.toString(), webpage).get("decision"));
            }
        }
        verdict.put("decision", clean ? "pass" : "high".equals(risk) ? "reject" : "review");
        if (!clean)
        {
            verdict.put("labels", Collections.singletonList("image"));
        }
    }

    Acs3HttpClient.Result sendImage(String url) throws IOException
    {
        JSONObject params = new JSONObject();
        params.put("imageUrl", url);
        params.put("infoType", "textInImage");
        return send("/green/2022-03-02/image/moderation", AssetAudit.IMAGE.submit, AssetAudit.IMAGE.service, params);
    }

    private enum AssetAudit
    {
        IMAGE("image", "baselineCheck", "ImageModeration", null,
                "jpg", "jpeg", "png", "webp", "gif", "bmp", "tif", "tiff", "ico", "svg", "heic", "avif"),
        VIDEO("video", "videoDetection", "VideoModeration", "VideoModerationResult",
                "mp4", "avi", "mov", "wmv", "flv", "mkv", "webm", "m4v", "3gp", "mpg", "mpeg", "asf", "rmvb", "rm", "ts"),
        AUDIO("audio", "audio_media_detection", "VoiceModeration", "VoiceModerationResult",
                "mp3", "wav", "aac", "flac", "ogg", "m4a", "wma", "opus", "amr"),
        FILE("file", "document_detection", "FileModeration", "DescribeFileModerationResult",
                "pdf", "doc", "docx", "ppt", "pptx", "pps", "ppsx", "xls", "xlsx", "xltx", "xltm", "xlsb", "xlsm", "html", "txt", "csv"),
        TEXT_FILE("text_file", FILE.service, FILE.submit, FILE.poll,
                "csv", "md", "markdown", "tsv", "json", "xml", "log", "rtf");

        final String label;
        final String service;
        final String submit;
        final String poll;
        final List<String> formats;

        AssetAudit(String label, String service, String submit, String poll, String... formats)
        {
            this.label = label;
            this.service = service;
            this.submit = submit;
            this.poll = poll;
            this.formats = Arrays.asList(formats);
        }

        static AssetAudit resolve(String kind, String format)
        {
            for (AssetAudit candidate : values())
            {
                if (candidate.label.equals(kind) && candidate.formats.contains(format))
                {
                    return candidate;
                }
            }
            throw new IllegalArgumentException("不支持的审核格式");
        }
    }

    // 只允许固定的业务错误返回给 Cloud，不透传 SDK 异常、文件链接或提供方原文。
    private static final class AuditFailure extends IOException
    {
        AuditFailure(String reason)
        {
            super(reason);
        }
    }

    @Override
    public Map<String, Object> auditPublishAsset(String kind, String format, String url, String taskId, Boolean hasAudio)
            throws IOException
    {
        boolean webpage = "webpage_image".equals(kind);
        AssetAudit type = AssetAudit.resolve(webpage ? "image" : kind, format);
        // Cloud 以 .txt 链接提供纯文本附件，交给文档审核覆盖全文，不下载或截断正文。
        String extension = type == AssetAudit.TEXT_FILE ? "txt" : format;
        if ((hasAudio != null && type != AssetAudit.VIDEO) || (url == null) == (taskId == null))
        {
            throw new IllegalArgumentException();
        }
        if (url != null)
        {
            URI uri = URI.create(url);
            if (url.length() > 2048 || !("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))
                    || uri.getHost() == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null
                    || uri.getRawFragment() != null || !ASSET_PATH.matcher(uri.getRawPath()).matches()
                    || !uri.getRawPath().endsWith("." + extension))
            {
                throw new IllegalArgumentException();
            }
        }
        else if (type.poll == null || !PROVIDER_ID.matcher(taskId).matches())
        {
            throw new IllegalArgumentException();
        }
        if (!isRealProvider() || StringUtils.isAnyBlank(accessKeyId, accessKeySecret))
        {
            throw new IOException("文件审核不可用");
        }
        Map<String, Object> verdict = new LinkedHashMap<>();
        if (taskId != null) verdict.put("taskId", taskId);
        try
        {
            if (type == AssetAudit.IMAGE)
            {
                auditPublishImage(url, verdict, webpage);
            }
            else
            {
                auditAsync(type, extension, url, taskId, hasAudio, verdict);
            }
        }
        catch (AuditFailure e)
        {
            verdict.put("decision", "error");
            verdict.put("reason", e.getMessage());
        }
        catch (IOException e)
        {
            log.warn("发布附件审核调用失败: kind={}, taskId={}, requestId={}", kind, taskId, verdict.get("requestId"));
            throw e;
        }
        log.info("发布附件审核: kind={}, format={}, taskId={}, requestId={}, decision={}, reason={}",
                kind, format, verdict.get("taskId"), verdict.get("requestId"), verdict.get("decision"), verdict.get("reason"));
        return verdict;
    }

    private void auditAsync(AssetAudit kind, String format, String url, String taskId, Boolean hasAudio,
            Map<String, Object> verdict) throws IOException
    {
        JSONObject params = new JSONObject();
        if (taskId == null)
        {
            params.put("url", url);
            if (kind == AssetAudit.FILE || kind == AssetAudit.TEXT_FILE)
            {
                params.put("docType", format);
            }
        }
        else
        {
            params.put("taskId", taskId);
        }
        JsonNode root = assetResponse(taskId == null ? kind.submit : kind.poll, kind.service, params, verdict);
        requireRequestId(root, verdict);
        int code = assetCode(root);
        JsonNode data = root.path("Data");
        JsonNode returnedId = assetField(data, "TaskId");
        if (taskId != null && ((!returnedId.isMissingNode() && !taskId.equals(returnedId.textValue()))
                || (code == 200 && kind == AssetAudit.VIDEO && returnedId.isMissingNode())))
        {
            throw new AuditFailure("文件审核任务不匹配");
        }
        if (taskId != null && (code == 280 || (kind == AssetAudit.VIDEO && code == 288)))
        {
            verdict.put("decision", "pending");
            return;
        }
        if (code != 200)
        {
            throw providerFailure(code);
        }
        if (taskId == null)
        {
            if (!returnedId.isTextual() || !PROVIDER_ID.matcher(returnedId.textValue()).matches())
            {
                throw new AuditFailure("提交文件审核失败，缺少有效任务编号");
            }
            verdict.put("taskId", returnedId.textValue());
            verdict.put("decision", "pending");
            return;
        }
        String risk = assetRisk(data);
        if ("none".equals(risk) && !hasManualAssetReview(data))
        {
            requireCleanAssetEvidence(kind, format, data, hasAudio);
            verdict.put("decision", "pass");
        }
        else
        {
            verdict.put("decision", "high".equals(risk) ? "reject" : "review");
            verdict.put("labels", Collections.singletonList(kind == AssetAudit.TEXT_FILE ? "file" : kind.label));
        }
    }

    private static void requireRequestId(JsonNode root, Map<String, Object> verdict) throws AuditFailure
    {
        String id = root.path("RequestId").textValue();
        if (id == null || !PROVIDER_ID.matcher(id).matches())
        {
            throw new AuditFailure("审核响应缺少有效请求编号");
        }
        verdict.put("requestId", id);
    }

    private static AuditFailure providerFailure(int code)
    {
        switch (code)
        {
            case 403:
            case 480: return new AuditFailure("审核服务繁忙，请稍后重试");
            case 404: return new AuditFailure("审核服务无法下载文件");
            case 405: return new AuditFailure("审核文件下载或转换超时");
            case 406: return new AuditFailure("文件超过审核服务大小限制");
            case 407: return new AuditFailure("审核服务不支持此文件格式");
            case 408: return new AuditFailure("审核服务未开通或无权限");
            case 409: return new AuditFailure("审核任务不存在或已过期");
            default: return new AuditFailure("文件审核失败，状态码：" + code);
        }
    }

    private JsonNode assetResponse(String action, String scenario, JSONObject serviceParams, Map<String, Object> verdict)
            throws IOException
    {
        // Green OpenAPI 的异步审核使用 RPC POST / 和表单，不是图文审核的 JSON 路径。
        // This SDK closes the HTTP response before returning a raw stream; use its JSON decoding.
        Params api = new Params().setAction(action).setVersion(API_VERSION).setProtocol("HTTPS")
                .setPathname("/").setMethod("POST").setStyle("RPC").setAuthType("AK")
                .setReqBodyType("formData").setBodyType("json");
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("Service", scenario);
        fields.put("ServiceParameters", serviceParams.toJSONString());
        Map<String, ?> response;
        try
        {
            response = callAssetApi(api, new OpenApiRequest().setBody(fields));
        }
        catch (TeaException e)
        {
            // SDK 将 HTTP 4xx 转为异常；只提取校验过的编号和业务码。
            Object id = e.getData() == null ? null : e.getData().get("RequestId");
            if (id instanceof String && PROVIDER_ID.matcher((String) id).matches())
            {
                verdict.put("requestId", id);
            }
            if (e.getCode() != null && e.getCode().matches("4[0-9]{2}"))
            {
                throw providerFailure(Integer.parseInt(e.getCode()));
            }
            throw new IOException("文件审核接口调用失败", e);
        }
        catch (Exception e)
        {
            throw new IOException("文件审核接口调用失败", e);
        }
        Object status = response.get("statusCode");
        if (!Integer.valueOf(200).equals(status) && !Integer.valueOf(280).equals(status)
                && !Integer.valueOf(288).equals(status))
        {
            if (status instanceof Integer && (Integer) status >= 400 && (Integer) status < 500)
            {
                throw providerFailure((Integer) status);
            }
            throw new IOException("文件审核请求失败");
        }
        if (!(response.get("body") instanceof Map))
        {
            throw new AuditFailure("文件审核响应不完整");
        }
        byte[] body = JSON.toJSONBytes(response.get("body"));
        if (body.length > MAX_ASSET_RESULT_BYTES)
        {
            throw new AuditFailure("文件审核响应过大");
        }
        JsonNode root = PUBLISH_JSON.readTree(body);
        if (root == null || (!Integer.valueOf(200).equals(status) && assetCode(root) != ((Integer) status).intValue()))
        {
            throw new AuditFailure("文件审核响应异常");
        }
        return root;
    }

    Map<String, ?> callAssetApi(Params api, OpenApiRequest request) throws Exception
    {
        Client client = new Client(new Config().setEndpoint(resolveEndpoint())
                .setAccessKeyId(accessKeyId).setAccessKeySecret(accessKeySecret));
        return client.callApi(api, request, new RuntimeOptions().setAutoretry(false)
                .setConnectTimeout(Math.max(1, Math.min(connectTimeout, 3000)))
                .setReadTimeout(Math.max(1, Math.min(readTimeout, 8000))));
    }

    private static int assetCode(JsonNode root) throws IOException
    {
        JsonNode code = root.path("Code");
        if (code.isInt())
        {
            return code.intValue();
        }
        // 视频和文档的结果接口也将 Code 声明为字符串。
        if (code.isTextual() && code.textValue().matches("[0-9]{3}"))
        {
            return Integer.parseInt(code.textValue());
        }
        throw new AuditFailure("无效文件审核状态码");
    }

    private static JsonNode assetField(JsonNode data, String title) throws IOException
    {
        String lower = Character.toLowerCase(title.charAt(0)) + title.substring(1);
        if (data.has(title) && data.has(lower))
        {
            throw new AuditFailure("重复的文件审核字段");
        }
        return data.has(title) ? data.get(title) : data.path(lower);
    }

    private static String assetRisk(JsonNode data) throws IOException
    {
        String risk = assetField(data, "RiskLevel").textValue();
        if (!LEVELS.contains(risk))
        {
            throw new AuditFailure("无效文件审核风险等级");
        }
        return risk;
    }

    private static boolean hasManualAssetReview(JsonNode data)
    {
        return data.hasNonNull("ManualTaskId") || data.hasNonNull("manualTaskId");
    }

    private static void requireCleanAssetEvidence(AssetAudit kind, String format, JsonNode data, Boolean hasAudio)
            throws IOException
    {
        switch (kind)
        {
            case VIDEO:
                JsonNode frames = assetField(data, "FrameResult");
                requireCleanAssetRisk(frames);
                JsonNode count = frames.path("FrameNum");
                JsonNode details = frames.path("Frames");
                // FrameNum 是返回的明细数；仅返回风险的模式允许两个明细数组为空。
                if (!count.isInt() || !details.isArray() || count.intValue() != details.size())
                {
                    throw new AuditFailure("缺少视频帧审核结果");
                }
                requireCleanDetails(details);
                JsonNode audio = assetField(data, "AudioResult");
                if (audio.isMissingNode() || audio.isNull())
                {
                    if (Boolean.FALSE.equals(hasAudio)) break;
                    throw new AuditFailure("缺少视频音轨审核结果");
                }
                requireCleanAssetRisk(audio);
                JsonNode slices = audio.path("SliceDetails");
                // 无声视频可能只有音轨风险结论，没有切片字段。
                if (Boolean.FALSE.equals(hasAudio) && (slices.isMissingNode() || slices.isNull())) break;
                if (!slices.isArray()) throw new AuditFailure("缺少视频音轨切片审核结果");
                if (!slices.isEmpty()) requireCleanSlices(audio);
                break;
            case AUDIO:
                requireCleanSlices(data);
                break;
            case FILE:
            case TEXT_FILE:
                requireCleanPages(data, "txt".equals(format));
                break;
            default:
                throw new AuditFailure("不支持的文件审核类型");
        }
    }

    private static void requireCleanSlices(JsonNode audio) throws IOException
    {
        JsonNode slices = audio.path("SliceDetails");
        if (!slices.isArray() || slices.size() == 0)
        {
            throw new AuditFailure("缺少音频切片审核结果");
        }
        for (JsonNode slice : slices)
        {
            requireCleanAssetRisk(slice);
            JsonNode start = slice.path("StartTime");
            JsonNode end = slice.path("EndTime");
            if (!start.isIntegralNumber() || !end.isIntegralNumber()
                    || start.longValue() < 0 || end.longValue() < start.longValue())
            {
                throw new AuditFailure("无效音频切片时间");
            }
        }
    }

    private static void requireCleanPages(JsonNode data, boolean textOnly) throws IOException
    {
        JsonNode summary = assetField(data, "PageSummary");
        JsonNode pageCount = assetField(summary, "PageSum");
        JsonNode pages = assetField(data, "PageResult");
        requireCleanAssetRisk(assetField(summary, "TextSummary"));
        JsonNode imageSummary = assetField(summary, "ImageSummary");
        if (!textOnly || (!imageSummary.isMissingNode() && !imageSummary.isNull()))
        {
            requireCleanAssetRisk(imageSummary);
        }
        if (!pageCount.isInt() || pageCount.intValue() <= 0 || !pages.isArray() || pages.size() != pageCount.intValue())
        {
            throw new AuditFailure("文档审核页数不完整");
        }
        BitSet seen = new BitSet(pages.size());
        for (JsonNode page : pages)
        {
            JsonNode pageNum = assetField(page, "PageNum");
            if (!pageNum.isInt() || pageNum.intValue() <= 0 || pageNum.intValue() > pages.size()
                    || seen.get(pageNum.intValue() - 1))
            {
                throw new AuditFailure("文档审核页码异常");
            }
            seen.set(pageNum.intValue() - 1);
            int text = requireCleanTextDetails(assetField(page, "TextResult"));
            int image = requireCleanDetails(assetField(page, "ImageResult"));
            if (hasManualAssetReview(page) || (textOnly ? text == 0 : image == 0))
            {
                throw new AuditFailure("缺少文档页面审核结果");
            }
        }
    }

    private static int requireCleanTextDetails(JsonNode result) throws IOException
    {
        if (!result.isArray()) return requireCleanDetails(result);
        for (JsonNode part : result)
        {
            // 文档总风险和文本汇总已校验；逐段结果可能用 Labels 代替 RiskLevel。
            JsonNode labels = assetField(part, "Labels");
            if (!labels.isMissingNode() && (!labels.isTextual()
                    || !(labels.textValue().isEmpty() || "nonLabel".equals(labels.textValue()))))
            {
                throw new AuditFailure("文档文本审核结果不一致");
            }
            if (!assetField(part, "RiskLevel").isMissingNode())
            {
                requireCleanAssetRisk(part);
            }
            else if (labels.isMissingNode() || hasManualAssetReview(part)
                    || !assetField(part, "Text").isTextual() || StringUtils.isBlank(assetField(part, "Service").textValue()))
            {
                throw new AuditFailure("文档文本审核结果不完整");
            }
        }
        return result.size();
    }

    private static int requireCleanDetails(JsonNode result) throws IOException
    {
        if (result.isMissingNode() || result.isNull())
        {
            return 0;
        }
        if (!result.isArray())
        {
            throw new AuditFailure("无效审核明细");
        }
        for (JsonNode part : result)
        {
            requireCleanAssetRisk(part);
        }
        return result.size();
    }

    private static void requireCleanAssetRisk(JsonNode data) throws IOException
    {
        if (!"none".equals(assetRisk(data)) || hasManualAssetReview(data))
        {
            throw new AuditFailure("文件审核风险结果不一致");
        }
    }

    private String publishLevel(Acs3HttpClient.Result response, Set<String> categories, boolean allowOrdinaryAds) throws IOException
    {
        if (response.getStatus() != 200 || StringUtils.isBlank(response.getBody()))
        {
            throw new IOException("内容安全接口请求失败");
        }
        JsonNode root = PUBLISH_JSON.readTree(response.getBody());
        JsonNode data = root.path("Data");
        if (!root.path("Code").isInt() || root.path("Code").intValue() != 200
                || !"OK".equals(root.path("Message").textValue())
                || StringUtils.isBlank(root.path("RequestId").textValue()) || !data.isObject())
        {
            throw new IOException("内容安全接口响应不完整");
        }
        String labels = resultField(data, "labels", "Labels");
        String reason = resultField(data, "reason", "Reason");
        // TextModeration 正常无命中时两个字段均为空字符串，缺字段或 null 不能等同于无风险。
        String level = "none";
        boolean adsOnly = allowOrdinaryAds && !labels.isEmpty() && !"nonLabel".equalsIgnoreCase(labels);
        if (!labels.isEmpty() && !"nonLabel".equalsIgnoreCase(labels))
        {
            for (String label : labels.split(",", -1))
            {
                if (StringUtils.isBlank(label))
                {
                    throw new IOException("无效审核标签");
                }
                String category = label.trim().toLowerCase(Locale.ROOT);
                if (allowOrdinaryAds && ordinaryAd(category))
                {
                    continue;
                }
                adsOnly = false;
                level = higher(level, labelLevel(category));
                categories.add(HIGH_LABELS.contains(category) || MARK_ONLY_LABELS.contains(category)
                        ? category : "unknown");
            }
        }
        if (!reason.isEmpty())
        {
            JsonNode detail = PUBLISH_JSON.readTree(reason);
            String risk = detail.path("riskLevel").textValue();
            if (!LEVELS.contains(risk) || ("none".equals(risk) && detail.size() != 1))
            {
                throw new IOException("无效审核风险等级");
            }
            level = higher(level, risk);
        }
        if (hasManualAssetReview(data))
        {
            level = higher(level, "medium");
        }
        else if (adsOnly && !"high".equals(level))
        {
            return "none";
        }
        if (!"none".equals(level) && (adsOnly || labels.isEmpty() || "nonLabel".equalsIgnoreCase(labels)))
        {
            categories.add("unknown");
        }
        return level;
    }

    private static String resultField(JsonNode data, String key, String alternate) throws IOException
    {
        JsonNode value = data.has(key) ? data.get(key) : data.path(alternate);
        if (!value.isTextual() || (data.has(key) && data.has(alternate)))
        {
            throw new IOException("内容安全接口字段异常");
        }
        return value.textValue();
    }

    @Override
    public AuditResult audit(String text)
    {
        if (StringUtils.isEmpty(text) || text.trim().isEmpty())
        {
            return pass("empty", isRealProvider() ? PROVIDER_ALIYUN : PROVIDER_MOCK);
        }
        if (!isRealProvider())
        {
            return mockAudit(text);
        }

        List<String> chunks = chunk(text, MAX_CONTENT_CHARS);
        int total = chunks.size();
        int budget = Math.max(1, maxCalls);
        int[] picked = pickIndexes(total, budget);

        List<JSONObject> responses = new ArrayList<>();
        Set<String> hits = new LinkedHashSet<>();
        String worstLevel = "none";
        String worstTip = null;
        String worstWords = null;
        int failed = 0;

        for (int idx : picked)
        {
            try
            {
                JSONObject data = callOnce(chunks.get(idx));
                responses.add(data);

                // 实测接口返回小写字段（labels/reason/descriptions），此处兼容大小写两种写法
                String labels = pick(data, "labels", "Labels");
                if (StringUtils.isNotEmpty(labels) && !"nonLabel".equalsIgnoreCase(labels.trim()))
                {
                    for (String raw : labels.split(","))
                    {
                        String label = raw.trim();
                        if (label.isEmpty() || "nonLabel".equalsIgnoreCase(label))
                        {
                            continue;
                        }
                        hits.add(label);
                        worstLevel = higher(worstLevel, labelLevel(label));
                    }
                }

                // Reason 是 JSON 字符串：{"riskLevel":"high","riskTips":"...","riskWords":"..."}
                String reasonStr = pick(data, "reason", "Reason");
                if (StringUtils.isNotEmpty(reasonStr))
                {
                    JSONObject reason = null;
                    try
                    {
                        reason = JSON.parseObject(reasonStr);
                    }
                    catch (Exception ignore)
                    {
                        log.debug("Reason 解析失败: {}", reasonStr);
                    }
                    if (reason != null)
                    {
                        worstLevel = higher(worstLevel, apiLevel(reason.getString("riskLevel")));
                        if (worstTip == null)
                        {
                            String tip = reason.getString("riskTips");
                            worstTip = StringUtils.isNotEmpty(tip) ? tip
                                    : pick(data, "descriptions", "Descriptions");
                        }
                        if (worstWords == null)
                        {
                            worstWords = reason.getString("riskWords");
                        }
                    }
                }
            }
            catch (Exception e)
            {
                failed++;
                log.warn("内容安全 2.0 调用失败（第 {}/{} 段）: {}", idx + 1, total, e.getMessage());
            }
        }

        // 全部失败：不能判通过，必须转人工
        if (responses.isEmpty())
        {
            AuditResult r = new AuditResult();
            r.setSuggestion("review");
            r.setRiskLevel("low");
            r.setLabel("audit_error");
            r.setReason("内容安全接口调用全部失败（" + failed + " 段），已转人工复核");
            r.setProvider(PROVIDER_ALIYUN);
            return r;
        }

        AuditResult result = new AuditResult();
        result.setProvider(PROVIDER_ALIYUN);
        result.setRiskLevel(worstLevel);
        result.setSuggestion(suggestionOf(worstLevel));

        if (hits.isEmpty() && "none".equals(worstLevel))
        {
            result.setLabel("normal");
            if (failed > 0)
            {
                result.setReason(failed + " 段调用失败，其余未命中风险");
            }
        }
        else
        {
            String label = hits.isEmpty() ? "unknown" : hits.iterator().next();
            for (String h : hits)
            {
                if (labelLevel(h).equals(worstLevel))
                {
                    label = h;
                    break;
                }
            }
            result.setLabel(label);

            StringBuilder sb = new StringBuilder("命中标签：").append(String.join(",", hits));
            sb.append("（等级 ").append(worstLevel);
            if (StringUtils.isNotEmpty(worstTip))
            {
                sb.append("，子类 ").append(worstTip);
            }
            if (StringUtils.isNotEmpty(worstWords))
            {
                sb.append("，命中词 ").append(worstWords);
            }
            sb.append("）");
            sb.append("；本次审 ").append(picked.length).append("/").append(total).append(" 段");
            if (failed > 0)
            {
                sb.append("，失败 ").append(failed).append(" 段");
            }
            result.setReason(sb.toString());
        }

        result.setRawResponse(summarize(responses, total, picked.length));
        return result;
    }

    /**
     * 未显式配置 endpoint 时按 region 推导 2.0 接入点。
     */
    private String resolveEndpoint()
    {
        if (StringUtils.isNotEmpty(endpoint))
        {
            return endpoint;
        }
        String r = StringUtils.isEmpty(region) ? "cn-shanghai" : region;
        return "green-cip." + r + ".aliyuncs.com";
    }

    Acs3HttpClient.Result send(String content) throws IOException
    {
        JSONObject serviceParams = new JSONObject();
        serviceParams.put("content", content);

        return send(API_URI, API_ACTION, service, serviceParams);
    }

    private Acs3HttpClient.Result send(String uri, String action, String scenario, JSONObject serviceParams)
            throws IOException
    {
        JSONObject body = new JSONObject();
        body.put("Service", scenario);
        body.put("ServiceParameters", serviceParams.toJSONString());

        try
        {
            return Acs3HttpClient.post(resolveEndpoint(), uri, action, API_VERSION,
                    accessKeyId, accessKeySecret, body.toJSONString(), connectTimeout, readTimeout);
        }
        catch (Exception e)
        {
            throw new IOException("内容安全接口调用失败", e);
        }
    }

    /** 后台手动审核沿用原有响应兼容和转人工规则。 */
    private JSONObject callOnce(String content) throws IOException
    {
        Acs3HttpClient.Result response = send(content);

        int status = response.getStatus();
        String text = response.getBody() == null ? "" : response.getBody();

        if (status != 200)
        {
            throw new IOException("HTTP " + status + " " + abbreviate(text, 200));
        }

        JSONObject json = null;
        try
        {
            json = JSON.parseObject(text);
        }
        catch (Exception ignore)
        {
            // 落到下面的抛错
        }
        if (json == null)
        {
            throw new IOException("响应无法解析: " + abbreviate(text, 200));
        }

        Integer code = json.getInteger("Code");
        if (code == null || code != 200)
        {
            throw new IOException("Code=" + code + " Message=" + json.getString("Message"));
        }

        Object dataObj = json.get("Data");
        if (dataObj == null)
        {
            throw new IOException("Code=200 但未返回 Data: " + abbreviate(text, 200));
        }
        JSONObject data = null;
        if (dataObj instanceof JSONObject)
        {
            data = (JSONObject) dataObj;
        }
        else if (dataObj instanceof String)
        {
            data = JSON.parseObject((String) dataObj);
        }
        if (data == null)
        {
            throw new IOException("Data 结构无法识别: " + abbreviate(text, 200));
        }
        // 兜底：认不出 labels/reason 说明响应对不上（字段改名或非预期返回），
        // 按调用失败处理，交由上层转人工，绝不静默判为通过
        if (!data.containsKey("labels") && !data.containsKey("Labels")
                && !data.containsKey("reason") && !data.containsKey("Reason"))
        {
            throw new IOException("Data 字段结构未知（缺 labels/reason）: " + abbreviate(text, 200));
        }
        return data;
    }

    /**
     * 按 600 字符切段：先按段落装桶，超长段落再硬切，避免把词句切在中间。
     */
    private List<String> chunk(String text, int size)
    {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String para : text.split("\\r?\\n"))
        {
            String p = para.trim();
            if (p.isEmpty())
            {
                continue;
            }
            while (p.length() > size)
            {
                if (cur.length() > 0)
                {
                    out.add(cur.toString());
                    cur.setLength(0);
                }
                int cut = safeCut(p, size);
                out.add(p.substring(0, cut));
                p = p.substring(cut);
            }
            if (p.isEmpty())
            {
                continue;
            }
            if (cur.length() + p.length() + 1 > size)
            {
                out.add(cur.toString());
                cur.setLength(0);
            }
            if (cur.length() > 0)
            {
                cur.append('\n');
            }
            cur.append(p);
        }
        if (cur.length() > 0)
        {
            out.add(cur.toString());
        }
        return out;
    }

    /** 不把代理对（surrogate pair）切两半，否则会产出非法字符 */
    private int safeCut(String s, int size)
    {
        int cut = Math.min(size, s.length());
        if (cut > 1 && Character.isHighSurrogate(s.charAt(cut - 1)))
        {
            cut--;
        }
        return cut;
    }

    /**
     * 段数超预算时均匀抽样：必审首段和末段，中间等距取点，覆盖全文而非只看开头。
     */
    private int[] pickIndexes(int total, int budget)
    {
        if (total <= budget)
        {
            int[] all = new int[total];
            for (int i = 0; i < total; i++)
            {
                all[i] = i;
            }
            return all;
        }
        if (budget == 1)
        {
            return new int[] { 0 };
        }
        int[] picked = new int[budget];
        for (int i = 0; i < budget; i++)
        {
            picked[i] = (int) Math.round((double) i * (total - 1) / (budget - 1));
        }
        picked[budget - 1] = total - 1;
        return picked;
    }

    /** 标签 → 风险等级 */
    private String labelLevel(String label)
    {
        String l = label == null ? "" : label.toLowerCase();
        if (HIGH_LABELS.contains(l))
        {
            return "high";
        }
        if (MARK_ONLY_LABELS.contains(l))
        {
            return "medium";
        }
        // 阿里云会持续新增标签，未知标签按中危转人工，既不放过也不误删
        return "medium";
    }

    /** 接口返回的 riskLevel → 内部等级 */
    private String apiLevel(String level)
    {
        if (StringUtils.isEmpty(level))
        {
            return "none";
        }
        String l = level.toLowerCase();
        if ("high".equals(l))
        {
            return "high";
        }
        if ("medium".equals(l))
        {
            return "medium";
        }
        if ("low".equals(l))
        {
            return "low";
        }
        return "none";
    }

    private String suggestionOf(String level)
    {
        if ("high".equals(level))
        {
            return "block";
        }
        if ("medium".equals(level) || "low".equals(level))
        {
            return "review";
        }
        return "pass";
    }

    private String higher(String a, String b)
    {
        return LEVELS.indexOf(b) > LEVELS.indexOf(a) ? b : a;
    }

    /** 原始响应按段留档，单段截断，避免把 blob 级大文本塞进库 */
    private String summarize(List<JSONObject> responses, int total, int audited)
    {
        JSONObject summary = new JSONObject();
        summary.put("api", API_ACTION + "@" + API_VERSION);
        summary.put("service", service);
        summary.put("totalChunks", total);
        summary.put("auditedChunks", audited);
        JSONArray arr = new JSONArray();
        for (JSONObject r : responses)
        {
            arr.add(abbreviate(r.toJSONString(), 800));
        }
        summary.put("responses", arr);
        return summary.toJSONString();
    }

    /**
     * 按候选键名依次取值，用于兼容接口字段大小写差异（阿里云 2.0 实测为小写）。
     */
    private static String pick(JSONObject data, String... keys)
    {
        for (String key : keys)
        {
            Object v = data.get(key);
            if (v != null)
            {
                String s = String.valueOf(v);
                if (StringUtils.isNotEmpty(s))
                {
                    return s;
                }
            }
        }
        return null;
    }

    private String abbreviate(String s, int max)
    {
        if (s == null)
        {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }

    private AuditResult mockAudit(String text)
    {
        for (String w : MOCK_BAD_WORDS)
        {
            if (text.contains(w))
            {
                AuditResult r = new AuditResult();
                r.setSuggestion("block");
                r.setLabel("contraband");
                r.setRiskLevel("high");
                r.setReason("命中本地模拟词库：" + w);
                r.setProvider(PROVIDER_MOCK);
                r.setRate(99.0);
                return r;
            }
        }
        return pass("normal", PROVIDER_MOCK);
    }

    private AuditResult pass(String label, String provider)
    {
        AuditResult r = new AuditResult();
        r.setSuggestion("pass");
        r.setRiskLevel("none");
        r.setLabel(label);
        r.setProvider(provider);
        return r;
    }
}
