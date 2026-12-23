package com.ruoyi.web.service;

import java.io.IOException;
import java.util.Map;

import com.ruoyi.xmbj.domain.AuditResult;

/**
 * 内容安全审核服务。
 */
public interface ContentAuditService
{
    int MAX_PUBLISH_BYTES = 32_000;

    /**
     * 审核一段文本。
     *
     * @param text 待审文本
     * @return 审核结果，不会返回 null
     */
    AuditResult audit(String text);

    /** 发布前逐段审核，只有全部审核成功才返回 pass / review / reject。 */
    Map<String, Object> auditForPublish(String text, boolean allowOrdinaryAds) throws IOException;

    /** 提交 Cloud 审核链接或按 taskId 查询一次。仅在确认视频无音轨时传 hasAudio=false。 */
    Map<String, Object> auditPublishAsset(String kind, String format, String url, String taskId, Boolean hasAudio)
            throws IOException;

    /**
     * 当前是否走真实阿里云接口（false 表示降级为本地模拟）。
     */
    boolean isRealProvider();
}
