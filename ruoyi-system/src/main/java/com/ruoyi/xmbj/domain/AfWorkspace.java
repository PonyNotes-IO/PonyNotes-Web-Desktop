package com.ruoyi.xmbj.domain;

import java.util.Date;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import com.ruoyi.common.annotation.Excel;
import com.ruoyi.common.core.domain.BaseEntity;

public class AfWorkspace extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 空间 ID（导出的第一列，没有它导出文件里的行无法回指到具体空间） */
    @Excel(name = "空间ID")
    private String workspaceId;

    private String databaseStorageId;

    @Excel(name = "空间所有者用户ID")
    private Long ownerUid;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @Excel(name = "创建时间", width = 30, dateFormat = "yyyy-MM-dd HH:mm:ss")
    private Date createdAt;

    @Excel(name = "空间类型", readConverterExp = "0=个人空间,1=团队空间")
    private Integer workspaceType;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @Excel(name = "软删除时间", width = 30, dateFormat = "yyyy-MM-dd HH:mm:ss")
    private Date deletedAt;

    @Excel(name = "空间名称")
    private String workspaceName;

    /** 空间图标 URL：导出里没有意义（长 URL + 空值），不输出 */
    private String icon;

    /** 空间配置 jsonb：内部结构，导出不输出 */
    private String settings;

    @Excel(name = "是否已初始化", readConverterExp = "0=未初始化,1=已初始化")
    private Integer isInitialized;

    @Excel(name = "默认发布视图ID")
    private String defaultPublishedViewId;

    @Excel(name = "空间所有者")
    private String ownerName;

    /** 所有者手机号，列表里作副标题区分同名用户 */
    private String ownerPhone;

    /** 成员数（相关子查询，仅展示用） */
    @Excel(name = "成员数")
    private Long memberCount;

    /** 查询条件：成员规模 multi=多人协作 / single=仅一人（不落库） */
    private String memberScope;

    public void setWorkspaceId(String workspaceId) 
    {
        this.workspaceId = workspaceId;
    }

    public String getWorkspaceId() 
    {
        return workspaceId;
    }

    public void setDatabaseStorageId(String databaseStorageId) 
    {
        this.databaseStorageId = databaseStorageId;
    }

    public String getDatabaseStorageId() 
    {
        return databaseStorageId;
    }

    public void setOwnerUid(Long ownerUid) 
    {
        this.ownerUid = ownerUid;
    }

    public Long getOwnerUid() 
    {
        return ownerUid;
    }

    public void setCreatedAt(Date createdAt) 
    {
        this.createdAt = createdAt;
    }

    public Date getCreatedAt() 
    {
        return createdAt;
    }

    public void setWorkspaceType(Integer workspaceType) 
    {
        this.workspaceType = workspaceType;
    }

    public Integer getWorkspaceType() 
    {
        return workspaceType;
    }

    public void setDeletedAt(Date deletedAt) 
    {
        this.deletedAt = deletedAt;
    }

    public Date getDeletedAt() 
    {
        return deletedAt;
    }

    public void setWorkspaceName(String workspaceName) 
    {
        this.workspaceName = workspaceName;
    }

    public String getWorkspaceName() 
    {
        return workspaceName;
    }

    public void setIcon(String icon) 
    {
        this.icon = icon;
    }

    public String getIcon() 
    {
        return icon;
    }

    public void setSettings(String settings) 
    {
        this.settings = settings;
    }

    public String getSettings() 
    {
        return settings;
    }

    public void setIsInitialized(Integer isInitialized) 
    {
        this.isInitialized = isInitialized;
    }

    public Integer getIsInitialized() 
    {
        return isInitialized;
    }

    public void setOwnerName(String ownerName) 
    {
        this.ownerName = ownerName;
    }

    public String getOwnerName() 
    {
        return ownerName;
    }

    public void setOwnerPhone(String ownerPhone)
    {
        this.ownerPhone = ownerPhone;
    }

    public String getOwnerPhone()
    {
        return ownerPhone;
    }

    public void setMemberCount(Long memberCount)
    {
        this.memberCount = memberCount;
    }

    public Long getMemberCount()
    {
        return memberCount;
    }

    public void setMemberScope(String memberScope)
    {
        this.memberScope = memberScope;
    }

    public String getMemberScope()
    {
        return memberScope;
    }

    public void setDefaultPublishedViewId(String defaultPublishedViewId) 
    {
        this.defaultPublishedViewId = defaultPublishedViewId;
    }

    public String getDefaultPublishedViewId() 
    {
        return defaultPublishedViewId;
    }

    @Override
    public String toString() {
        return new ToStringBuilder(this,ToStringStyle.MULTI_LINE_STYLE)
            .append("workspaceId", getWorkspaceId())
            .append("databaseStorageId", getDatabaseStorageId())
            .append("ownerUid", getOwnerUid())
            .append("createdAt", getCreatedAt())
            .append("workspaceType", getWorkspaceType())
            .append("deletedAt", getDeletedAt())
            .append("workspaceName", getWorkspaceName())
            .append("icon", getIcon())
            .append("settings", getSettings())
            .append("isInitialized", getIsInitialized())
            .append("defaultPublishedViewId", getDefaultPublishedViewId())
            .append("ownerName", getOwnerName())
            .toString();
    }
}
