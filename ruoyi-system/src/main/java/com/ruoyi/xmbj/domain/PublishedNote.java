package com.ruoyi.xmbj.domain;

/**
 * 已发布笔记（af_published_collab）及其审核状态。
 */
public class PublishedNote
{
    private String workspaceId;

    private String viewId;

    private String publishName;

    private Long publishedBy;

    private String publisherName;

    private String publisherEmail;

    private String workspaceName;

    private String createdAt;

    private String updatedAt;

    /** 非空表示已下架 */
    private String unpublishedAt;

    private Boolean commentsEnabled;

    private Boolean duplicateEnabled;

    /** 审核状态：pending / pass / review / reject */
    private String auditStatus;

    /** 风险等级：none / low / medium / high */
    private String riskLevel;

    /** 命中标签 */
    private String label;

    /** 命中说明 */
    private String reason;

    /** 处理动作：none / offline / marked */
    private String action;

    private String auditedAt;

    private String provider;

    private String contentExcerpt;

    /** 审核原始响应，落库时转 jsonb */
    private String rawResponse;

    /** 操作人（后台账号） */
    private String operator;

    /** 详情页用：提取出的正文（不入库） */
    private String contentText;

    /** 查询条件：是否只看已下架 */
    private String offlineFlag;

    public String getWorkspaceId()
    {
        return workspaceId;
    }

    public void setWorkspaceId(String workspaceId)
    {
        this.workspaceId = workspaceId;
    }

    public String getViewId()
    {
        return viewId;
    }

    public void setViewId(String viewId)
    {
        this.viewId = viewId;
    }

    public String getPublishName()
    {
        return publishName;
    }

    public void setPublishName(String publishName)
    {
        this.publishName = publishName;
    }

    public Long getPublishedBy()
    {
        return publishedBy;
    }

    public void setPublishedBy(Long publishedBy)
    {
        this.publishedBy = publishedBy;
    }

    public String getPublisherName()
    {
        return publisherName;
    }

    public void setPublisherName(String publisherName)
    {
        this.publisherName = publisherName;
    }

    public String getPublisherEmail()
    {
        return publisherEmail;
    }

    public void setPublisherEmail(String publisherEmail)
    {
        this.publisherEmail = publisherEmail;
    }

    public String getWorkspaceName()
    {
        return workspaceName;
    }

    public void setWorkspaceName(String workspaceName)
    {
        this.workspaceName = workspaceName;
    }

    public String getCreatedAt()
    {
        return createdAt;
    }

    public void setCreatedAt(String createdAt)
    {
        this.createdAt = createdAt;
    }

    public String getUpdatedAt()
    {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt)
    {
        this.updatedAt = updatedAt;
    }

    public String getUnpublishedAt()
    {
        return unpublishedAt;
    }

    public void setUnpublishedAt(String unpublishedAt)
    {
        this.unpublishedAt = unpublishedAt;
    }

    public Boolean getCommentsEnabled()
    {
        return commentsEnabled;
    }

    public void setCommentsEnabled(Boolean commentsEnabled)
    {
        this.commentsEnabled = commentsEnabled;
    }

    public Boolean getDuplicateEnabled()
    {
        return duplicateEnabled;
    }

    public void setDuplicateEnabled(Boolean duplicateEnabled)
    {
        this.duplicateEnabled = duplicateEnabled;
    }

    public String getAuditStatus()
    {
        return auditStatus;
    }

    public void setAuditStatus(String auditStatus)
    {
        this.auditStatus = auditStatus;
    }

    public String getRiskLevel()
    {
        return riskLevel;
    }

    public void setRiskLevel(String riskLevel)
    {
        this.riskLevel = riskLevel;
    }

    public String getLabel()
    {
        return label;
    }

    public void setLabel(String label)
    {
        this.label = label;
    }

    public String getReason()
    {
        return reason;
    }

    public void setReason(String reason)
    {
        this.reason = reason;
    }

    public String getAction()
    {
        return action;
    }

    public void setAction(String action)
    {
        this.action = action;
    }

    public String getAuditedAt()
    {
        return auditedAt;
    }

    public void setAuditedAt(String auditedAt)
    {
        this.auditedAt = auditedAt;
    }

    public String getProvider()
    {
        return provider;
    }

    public void setProvider(String provider)
    {
        this.provider = provider;
    }

    public String getContentExcerpt()
    {
        return contentExcerpt;
    }

    public void setContentExcerpt(String contentExcerpt)
    {
        this.contentExcerpt = contentExcerpt;
    }

    public String getContentText()
    {
        return contentText;
    }

    public void setContentText(String contentText)
    {
        this.contentText = contentText;
    }

    public String getRawResponse()
    {
        return rawResponse;
    }

    public void setRawResponse(String rawResponse)
    {
        this.rawResponse = rawResponse;
    }

    public String getOperator()
    {
        return operator;
    }

    public void setOperator(String operator)
    {
        this.operator = operator;
    }

    public String getOfflineFlag()
    {
        return offlineFlag;
    }

    public void setOfflineFlag(String offlineFlag)
    {
        this.offlineFlag = offlineFlag;
    }
}
