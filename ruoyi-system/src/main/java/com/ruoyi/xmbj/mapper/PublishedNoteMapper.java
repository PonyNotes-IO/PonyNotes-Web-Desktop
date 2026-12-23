package com.ruoyi.xmbj.mapper;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Param;

import com.ruoyi.common.annotation.DataSource;
import com.ruoyi.common.enums.DataSourceType;
import com.ruoyi.xmbj.domain.PublishedNote;

/**
 * 已发布笔记查询与审核处理（走测试服 PostgreSQL 从库）。
 */
@DataSource(DataSourceType.SLAVE)
public interface PublishedNoteMapper
{
    /**
     * 发布笔记列表（含审核状态）。
     */
    List<PublishedNote> selectPublishedNoteList(PublishedNote query);

    /**
     * 单条发布笔记详情（含审核状态）。
     */
    PublishedNote selectPublishedNote(@Param("workspaceId") String workspaceId, @Param("viewId") String viewId);

    PublishedNote selectPublishedNoteDetail(@Param("workspaceId") String workspaceId, @Param("viewId") String viewId);

    int renewReviewAssets(@Param("workspaceId") String workspaceId, @Param("viewId") String viewId);

    /**
     * 取发布快照二进制（base64 编码，规避 bytea 类型处理器差异），用于提取正文。
     */
    String selectPublishedBlob(@Param("workspaceId") String workspaceId, @Param("viewId") String viewId);

    List<Map<String, Object>> reviewAssets(@Param("workspaceId") String workspaceId, @Param("viewId") String viewId);

    int refreshAssetToken(@Param("id") String id, @Param("token") String token);

    boolean isCurrentAsset(@Param("id") String id);

    /**
     * 公开分享页取数：笔记快照、发布状态及发布者的公开昵称和头像地址。
     *
     * <p>与 {@link #selectPublishedNote} 的区别：这里不返回分享人 uid / 手机号 / 邮箱，
     * 也不返回审核结论——分享页是匿名可访问的页面，只该暴露读者需要的信息。
     *
     * @return 记录不存在时返回 null
     */
    Map<String, Object> selectPublicShareView(@Param("workspaceId") String workspaceId,
                                               @Param("viewId") String viewId);

    Map<String, Object> selectPublicShareAsset(@Param("workspaceId") String workspaceId,
                                              @Param("viewId") String viewId,
                                              @Param("assetId") String assetId);

    /**
     * 审核总览计数（发布总数 / 下架数 / 各审核结论数量 / 今日审核量）。
     */
    Map<String, Object> selectAuditStats();

    /**
     * 近 N 天每日审核量，用于趋势图。
     */
    List<Map<String, Object>> selectAuditTrend(@Param("days") int days);

    /**
     * 下架：写 unpublished_at。
     */
    int offlinePublishedNote(@Param("workspaceId") String workspaceId, @Param("viewId") String viewId);

    /**
     * 恢复上架：清空 unpublished_at。
     */
    int restorePublishedNote(@Param("workspaceId") String workspaceId, @Param("viewId") String viewId);

    /**
     * 写入/更新审核记录。
     */
    int upsertAudit(PublishedNote note);

    /**
     * 只记录人工动作（人工下架 / 恢复上架），不动 AI 审核结论。
     *
     * <p>审核结论（audit_status / risk_level / label / content_excerpt / raw_response）是判定证据，
     * 人工处置不应覆盖它，否则事后无法复查为什么被判违规。
     *
     * @param reason 为 null 时保留原审核说明（恢复上架场景）
     */
    int upsertManualAction(@Param("workspaceId") String workspaceId,
                           @Param("viewId") String viewId,
                           @Param("action") String action,
                           @Param("reason") String reason,
                           @Param("operator") String operator);

    /**
     * 给作者写站内信通知。
     */
    int insertNotification(@Param("workspaceId") String workspaceId,
                           @Param("recipientUid") Long recipientUid,
                           @Param("notificationType") String notificationType,
                           @Param("payload") String payload);
}
