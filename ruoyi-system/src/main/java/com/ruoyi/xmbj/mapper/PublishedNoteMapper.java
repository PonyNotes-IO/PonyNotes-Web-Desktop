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

    /**
     * 取发布快照二进制（base64 编码，规避 bytea 类型处理器差异），用于提取正文。
     */
    String selectPublishedBlob(@Param("workspaceId") String workspaceId, @Param("viewId") String viewId);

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
     * 给作者写站内信通知。
     */
    int insertNotification(@Param("workspaceId") String workspaceId,
                           @Param("recipientUid") Long recipientUid,
                           @Param("notificationType") String notificationType,
                           @Param("payload") String payload);
}
