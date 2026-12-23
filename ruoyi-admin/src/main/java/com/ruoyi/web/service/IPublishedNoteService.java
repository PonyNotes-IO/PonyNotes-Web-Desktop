package com.ruoyi.web.service;

import java.util.List;
import java.util.Map;

import com.ruoyi.xmbj.domain.PublishedNote;

/**
 * 发布笔记管理服务。
 */
public interface IPublishedNoteService
{
    List<PublishedNote> selectPublishedNoteList(PublishedNote query);

    /**
     * 审核总览：计数 + 近 N 天趋势，供看板与列表页 KPI 使用。
     */
    Map<String, Object> overview(int trendDays);

    /**
     * 详情：返回发布时的笔记快照和资源映射。
     */
    PublishedNote selectPublishedNoteDetail(String workspaceId, String viewId);

    /**
     * 审核单条发布笔记。
     *
     * @param autoHandle 高危是否自动下架并通知作者
     * @param operator   操作人
     * @return 审核后的笔记（含审核结论）
     */
    PublishedNote auditOne(String workspaceId, String viewId, boolean autoHandle, String operator);

    /**
     * 人工下架并通知作者。
     */
    int offline(String workspaceId, String viewId, String reason, String operator);

    /**
     * 恢复上架。
     */
    int restore(String workspaceId, String viewId, String operator);

    /**
     * 提取送审文本，受单次审核长度限制。
     */
    String extractContent(String workspaceId, String viewId);
}
