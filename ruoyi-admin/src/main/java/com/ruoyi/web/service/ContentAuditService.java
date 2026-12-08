package com.ruoyi.web.service;

import com.ruoyi.xmbj.domain.AuditResult;

/**
 * 内容安全审核服务。
 */
public interface ContentAuditService
{
    /**
     * 审核一段文本。
     *
     * @param text 待审文本
     * @return 审核结果，不会返回 null
     */
    AuditResult audit(String text);

    /**
     * 当前是否走真实阿里云接口（false 表示降级为本地模拟）。
     */
    boolean isRealProvider();
}
