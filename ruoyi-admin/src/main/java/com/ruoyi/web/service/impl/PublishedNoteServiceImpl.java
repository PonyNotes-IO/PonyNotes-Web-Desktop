package com.ruoyi.web.service.impl;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.alibaba.fastjson.JSONObject;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.web.service.ContentAuditService;
import com.ruoyi.web.service.IPublishedNoteService;
import com.ruoyi.xmbj.domain.AuditResult;
import com.ruoyi.xmbj.domain.PublishedNote;
import com.ruoyi.xmbj.mapper.PublishedNoteMapper;
import com.ruoyi.xmbj.util.NoteTextExtractor;

/**
 * 发布笔记管理服务实现：正文提取 → 内容安全审核 → 分级处置 → 通知作者。
 */
@Service
public class PublishedNoteServiceImpl implements IPublishedNoteService
{
    private static final Logger log = LoggerFactory.getLogger(PublishedNoteServiceImpl.class);

    /** 送审文本上限，阿里云文本审核单次建议不超过 1 万字符 */
    private static final int AUDIT_TEXT_LIMIT = 8000;

    /** 落库的正文摘要长度 */
    private static final int EXCERPT_LIMIT = 500;

    /** 通知类型：内容违规 */
    private static final String NOTIFY_TYPE_VIOLATION = "content_violation";

    @Autowired
    private PublishedNoteMapper publishedNoteMapper;

    @Autowired
    private ContentAuditService contentAuditService;

    @Autowired
    private ScheduledExecutorService scheduledExecutorService;

    @Value("${FRONTEND_DOMAIN:}")
    private String site;

    @Override
    public List<PublishedNote> selectPublishedNoteList(PublishedNote query)
    {
        return publishedNoteMapper.selectPublishedNoteList(query);
    }

    @Override
    public Map<String, Object> overview(int trendDays)
    {
        Map<String, Object> stats = publishedNoteMapper.selectAuditStats();
        List<Map<String, Object>> trend = publishedNoteMapper.selectAuditTrend(trendDays <= 0 ? 14 : trendDays);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("stats", stats == null ? new LinkedHashMap<String, Object>() : stats);
        out.put("trend", trend);
        return out;
    }

    @Override
    public PublishedNote selectPublishedNoteDetail(String workspaceId, String viewId)
    {
        publishedNoteMapper.renewReviewAssets(workspaceId, viewId);
        PublishedNote note = publishedNoteMapper.selectPublishedNoteDetail(workspaceId, viewId);
        if (note == null)
        {
            throw new ServiceException("发布笔记不存在或已取消发布");
        }
        return note;
    }

    @Override
    public String extractContent(String workspaceId, String viewId)
    {
        String base64 = publishedNoteMapper.selectPublishedBlob(workspaceId, viewId);
        if (StringUtils.isEmpty(base64))
        {
            return "";
        }
        try
        {
            // PostgreSQL 的 encode(...,'base64') 每 76 字符插入换行，必须用 MIME 解码器
            byte[] blob = Base64.getMimeDecoder().decode(base64);
            return NoteTextExtractor.extract(blob, AUDIT_TEXT_LIMIT);
        }
        catch (IllegalArgumentException e)
        {
            log.warn("发布快照 base64 解码失败: {}/{}", workspaceId, viewId, e);
            return "";
        }
    }

    @Override
    public PublishedNote auditOne(String workspaceId, String viewId, boolean autoHandle, String operator)
    {
        PublishedNote note = publishedNoteMapper.selectPublishedNote(workspaceId, viewId);
        if (note == null)
        {
            throw new ServiceException("发布笔记不存在或已取消发布");
        }

        String content = extractContent(workspaceId, viewId);
        if (StringUtils.isEmpty(content))
        {
            // 提取不到正文时只审标题，属于降级审核，必须留痕便于排查
            log.warn("未能从发布笔记中提取到正文，本次仅审核标题: {}/{}", workspaceId, viewId);
        }
        String auditText = (StringUtils.isEmpty(note.getPublishName()) ? "" : note.getPublishName() + "\n") + content;
        if (StringUtils.isEmpty(auditText.trim()))
        {
            throw new ServiceException("未能从该笔记中提取到可审核的文本");
        }

        AuditResult result = contentAuditService.audit(auditText);
        if (result.isPass())
        {
            List<Map<String, Object>> assets = publishedNoteMapper.reviewAssets(workspaceId, viewId);
            if (!assets.isEmpty())
            {
                if (assets.stream().anyMatch(a -> a.get("kind") == null))
                {
                    result.setRiskLevel("medium");
                    result.setSuggestion("review");
                    result.setReason("旧版附件没有可复审的原件引用，请重新发布后复审");
                }
                else
                {
                    note.setAuditStatus("pending");
                    note.setAction("none");
                    note.setOperator(operator);
                    note.setReason("正在复审图片和附件");
                    publishedNoteMapper.upsertAudit(note);
                    scheduledExecutorService.execute(() -> reviewMedia(note, assets, result, content, autoHandle,
                            operator, System.nanoTime() + TimeUnit.MINUTES.toNanos(30)));
                    return note;
                }
            }
        }
        return finishAudit(note, result, content, autoHandle, operator);
    }

    private void reviewMedia(PublishedNote note, List<Map<String, Object>> assets, AuditResult result,
                             String content, boolean autoHandle, String operator, long deadline)
    {
        String revision = (String) assets.get(0).get("id");
        if (!publishedNoteMapper.isCurrentAsset(revision)) return;
        boolean pending = false;
        int active = 0;
        for (Map<String, Object> asset : assets)
        {
            if (Boolean.TRUE.equals(asset.get("done"))) continue;
            if (++active > 8) { pending = true; break; }
            String kind = (String) asset.get("kind");
            String format = (String) asset.get("format");
            String task = (String) asset.get("taskId");
            String url = null;
            String decision;
            try
            {
                if (System.nanoTime() >= deadline || StringUtils.isBlank(site)) throw new IOException();
                if (task == null)
                {
                    String token = UUID.randomUUID().toString();
                    if (publishedNoteMapper.refreshAssetToken((String) asset.get("id"), token) != 1) throw new IOException();
                    url = site.replaceFirst("/+$", "") + "/api/publish-assets/audit/" + token + "."
                            + ("text_file".equals(kind) ? "txt" : format);
                }
                Map<String, Object> verdict = contentAuditService.auditPublishAsset(kind, format, url, task,
                        (Boolean) asset.get("has_audio"));
                decision = (String) verdict.get("decision");
                if ("pending".equals(decision))
                {
                    if (verdict.get("taskId") == null) throw new IOException();
                    asset.put("taskId", verdict.get("taskId"));
                    pending = true;
                    continue;
                }
            }
            catch (IOException | IllegalArgumentException e)
            {
                decision = "error";
            }
            if (!"pass".equals(decision))
            {
                result.setSuggestion("review");
                result.setRiskLevel("reject".equals(decision) ? "high" : "medium");
                result.setLabel(kind);
                result.setReason(asset.get("name") + ("error".equals(decision) ? "：复审服务不可用，请重试" : "：附件复审未通过"));
                pending = false;
                break;
            }
            asset.put("done", true);
        }
        if (pending)
        {
            scheduledExecutorService.schedule(() -> reviewMedia(note, assets, result, content, autoHandle,
                    operator, deadline), 10, TimeUnit.SECONDS);
        }
        else if (publishedNoteMapper.isCurrentAsset(revision))
        {
            finishAudit(note, result, content, autoHandle, operator);
        }
    }

    private PublishedNote finishAudit(PublishedNote note, AuditResult result, String content, boolean autoHandle, String operator)
    {
        String workspaceId = note.getWorkspaceId();
        String viewId = note.getViewId();

        // 分级处置：高危自动下架，其余违规进人工复核
        String auditStatus;
        String action;
        boolean needOffline = false;
        if ("pass".equalsIgnoreCase(result.getSuggestion()))
        {
            auditStatus = "pass";
            action = "none";
        }
        else if ("high".equalsIgnoreCase(result.getRiskLevel()))
        {
            auditStatus = "reject";
            action = autoHandle ? "offline" : "marked";
            needOffline = autoHandle;
        }
        else
        {
            auditStatus = "review";
            action = "marked";
        }

        note.setAuditStatus(auditStatus);
        note.setRiskLevel(result.getRiskLevel());
        note.setLabel(result.getLabel());
        note.setReason(result.getReason());
        note.setAction(action);
        note.setProvider(result.getProvider());
        note.setRawResponse(trimRaw(result.getRawResponse()));
        note.setContentExcerpt(excerpt(content));
        note.setOperator(operator);

        if (needOffline)
        {
            int rows = publishedNoteMapper.offlinePublishedNote(workspaceId, viewId);
            if (rows > 0)
            {
                note.setUnpublishedAt("已下架");
                notifyAuthor(note, "您的发布笔记《" + safeName(note) + "》因内容违规已被下架。"
                        + (StringUtils.isEmpty(result.getReason()) ? "" : "原因：" + result.getReason()));
            }
            else
            {
                // 本来就处于下架态，没有真的执行下架，别记成 offline
                action = "marked";
            }
        }

        publishedNoteMapper.upsertAudit(note);
        log.info("发布笔记审核完成 workspace={} view={} status={} risk={} action={} provider={}",
                workspaceId, viewId, auditStatus, result.getRiskLevel(), action, result.getProvider());
        return note;
    }

    @Override
    public int offline(String workspaceId, String viewId, String reason, String operator)
    {
        PublishedNote note = publishedNoteMapper.selectPublishedNote(workspaceId, viewId);
        if (note == null)
        {
            throw new ServiceException("发布笔记不存在或已取消发布");
        }
        int rows = publishedNoteMapper.offlinePublishedNote(workspaceId, viewId);
        if (rows > 0)
        {
            // 人工下架只记录动作，不覆盖 AI 判定：一条「通过 / 无风险」的笔记被手工下架，
            // 如果强行改成「违规 / 高危」，页面与统计都会失真
            String why = StringUtils.isEmpty(reason) ? "管理员人工下架" : "管理员人工下架：" + reason.trim();
            if (StringUtils.isNotEmpty(note.getReason()))
            {
                why = why + "（原审核说明：" + StringUtils.substring(note.getReason(), 0, 200) + "）";
            }
            publishedNoteMapper.upsertManualAction(workspaceId, viewId, "offline", why, operator);
            note.setAction("offline");
            note.setReason(why);
            note.setOperator(operator);
            notifyAuthor(note, "您的发布笔记《" + safeName(note) + "》已被管理员下架。"
                    + (StringUtils.isEmpty(reason) ? "" : "原因：" + reason));
        }
        return rows;
    }

    @Override
    public int restore(String workspaceId, String viewId, String operator)
    {
        int rows = publishedNoteMapper.restorePublishedNote(workspaceId, viewId);
        if (rows > 0)
        {
            PublishedNote note = publishedNoteMapper.selectPublishedNote(workspaceId, viewId);
            if (note != null)
            {
                // 恢复上架只改动作；审核结论、风险等级、命中标签、正文摘录与原始返回全都保留，
                // 否则违规证据被抹掉，事后无从复查
                String why = StringUtils.isEmpty(note.getReason())
                        ? "管理员恢复上架"
                        : StringUtils.substring(note.getReason(), 0, 300) + "｜管理员恢复上架";
                publishedNoteMapper.upsertManualAction(workspaceId, viewId, "restored", why, operator);
                note.setAction("restored");
                note.setOperator(operator);
                notifyAuthor(note, "您的发布笔记《" + safeName(note) + "》已恢复上架。");
            }
        }
        return rows;
    }

    /**
     * 写站内信通知作者。
     */
    private void notifyAuthor(PublishedNote note, String body)
    {
        if (note.getPublishedBy() == null)
        {
            log.warn("发布笔记缺少作者 uid，跳过通知 view={}", note.getViewId());
            return;
        }
        JSONObject payload = new JSONObject();
        payload.put("title", "内容违规提醒");
        payload.put("body", body);
        payload.put("viewId", note.getViewId());
        payload.put("publishName", note.getPublishName());
        payload.put("riskLevel", note.getRiskLevel());
        payload.put("label", note.getLabel());
        try
        {
            publishedNoteMapper.insertNotification(note.getWorkspaceId(), note.getPublishedBy(),
                    NOTIFY_TYPE_VIOLATION, payload.toJSONString());
        }
        catch (Exception e)
        {
            log.error("写入站内信失败 view={} uid={}", note.getViewId(), note.getPublishedBy(), e);
        }
    }

    private String safeName(PublishedNote note)
    {
        return StringUtils.isEmpty(note.getPublishName()) ? "未命名" : note.getPublishName();
    }

    private String excerpt(String content)
    {
        if (StringUtils.isEmpty(content))
        {
            return null;
        }
        return content.length() > EXCERPT_LIMIT ? content.substring(0, EXCERPT_LIMIT) : content;
    }

    /** 原始响应可能很大，只留前 2000 字符，避免撑爆 jsonb 列 */
    private String trimRaw(String raw)
    {
        if (StringUtils.isEmpty(raw))
        {
            return null;
        }
        return raw.length() > 2000 ? raw.substring(0, 2000) : raw;
    }
}
