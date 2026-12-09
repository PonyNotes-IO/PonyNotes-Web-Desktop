package com.ruoyi.xmbj.domain;

import com.ruoyi.common.annotation.Excel;
import com.ruoyi.common.core.domain.BaseEntity;

/**
 * 快速笔记对象 af_quick_note
 *
 * 注意：真实表由 Go 端迁移创建，主键是 quick_note_id，正文存在 data(jsonb) 里，
 * 没有 id / content 列。实体字段按「页面展示需要」组织，正文由 SQL 里的 JSONPath 提取。
 *
 * @author 张继科
 * @date 2026-01-25
 */
public class AfQuickNote extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 笔记ID（quick_note_id） */
    private String id;

    /** 用户ID */
    @Excel(name = "用户ID")
    private Long uid;

    /** 工作空间ID */
    private String workspaceId;

    /** 笔记正文（由 data 里所有 insert 文本拼接，只读） */
    @Excel(name = "笔记内容", width = 60)
    private String content;

    /** 原始 data(jsonb) 文本，明细页展示，便于核对 App 真实结构 */
    private String rawData;

    /** 段落块数量（data 为数组时的长度） */
    @Excel(name = "段落数")
    private Integer blockCount;

    /** 所属用户昵称 */
    @Excel(name = "用户昵称")
    private String ownerName;

    /** 所属用户手机号 */
    @Excel(name = "手机号")
    private String phone;

    /** 空间名称 */
    @Excel(name = "空间名称")
    private String workspaceName;

    /** 创建时间（已按 Asia/Shanghai 格式化） */
    @Excel(name = "创建时间", width = 22)
    private String createdAt;

    /** 更新时间（已按 Asia/Shanghai 格式化） */
    @Excel(name = "更新时间", width = 22)
    private String updatedAt;

    public void setId(String id)
    {
        this.id = id;
    }

    public String getId()
    {
        return id;
    }

    public void setUid(Long uid)
    {
        this.uid = uid;
    }

    public Long getUid()
    {
        return uid;
    }

    public void setWorkspaceId(String workspaceId)
    {
        this.workspaceId = workspaceId;
    }

    public String getWorkspaceId()
    {
        return workspaceId;
    }

    public void setContent(String content)
    {
        this.content = content;
    }

    public String getContent()
    {
        return content;
    }

    public void setRawData(String rawData)
    {
        this.rawData = rawData;
    }

    public String getRawData()
    {
        return rawData;
    }

    public void setBlockCount(Integer blockCount)
    {
        this.blockCount = blockCount;
    }

    public Integer getBlockCount()
    {
        return blockCount;
    }

    public void setOwnerName(String ownerName)
    {
        this.ownerName = ownerName;
    }

    public String getOwnerName()
    {
        return ownerName;
    }

    public void setPhone(String phone)
    {
        this.phone = phone;
    }

    public String getPhone()
    {
        return phone;
    }

    public void setWorkspaceName(String workspaceName)
    {
        this.workspaceName = workspaceName;
    }

    public String getWorkspaceName()
    {
        return workspaceName;
    }

    public void setCreatedAt(String createdAt)
    {
        this.createdAt = createdAt;
    }

    public String getCreatedAt()
    {
        return createdAt;
    }

    public void setUpdatedAt(String updatedAt)
    {
        this.updatedAt = updatedAt;
    }

    public String getUpdatedAt()
    {
        return updatedAt;
    }

    @Override
    public String toString()
    {
        return "AfQuickNote{id='" + id + "', uid=" + uid + ", workspaceId='" + workspaceId
                + "', blockCount=" + blockCount + ", createdAt='" + createdAt + "', updatedAt='" + updatedAt + "'}";
    }
}
