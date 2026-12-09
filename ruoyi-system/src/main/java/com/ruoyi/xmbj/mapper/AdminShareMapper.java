package com.ruoyi.xmbj.mapper;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Param;

import com.ruoyi.common.annotation.DataSource;
import com.ruoyi.common.enums.DataSourceType;

/**
 * 文档模块：共享链接 + 撤回记录（PG 从库）。
 *
 * 两张页面共用同一个数据源 af_published_collab：
 *   共享链接 —— 全量记录，unpublished_at 为空即「生效中」；
 *   撤回记录 —— 只取 unpublished_at 非空的行，撤回动作本身就是写这个字段。
 *
 * 测试库缺字段的部分（分享范围、有效期、访问次数、撤回原因）如实返回空，
 * 由前端显示「未记录」，不做推导也不造假。
 */
@DataSource(DataSourceType.SLAVE)
public interface AdminShareMapper
{
    /** 共享链接列表 */
    List<Map<String, Object>> selectShareList(@Param("keyword") String keyword,
                                              @Param("status") String status);

    /** 共享链接统计（与列表同一套筛选，保证卡片与行数一致） */
    Map<String, Object> selectShareStats(@Param("keyword") String keyword,
                                         @Param("status") String status);

    /** 单条分享详情（查看内容弹窗用，不含正文） */
    Map<String, Object> selectShareDetail(@Param("workspaceId") String workspaceId,
                                          @Param("viewId") String viewId);

    /** 分享内容原文（base64，供下载） */
    String selectShareContent(@Param("workspaceId") String workspaceId,
                              @Param("viewId") String viewId);

    /** 撤回单条：写 unpublished_at + 把操作人并入 metadata.adminRevoke，记录不删除 */
    int revokeShare(@Param("workspaceId") String workspaceId,
                    @Param("viewId") String viewId,
                    @Param("operatorUid") Long operatorUid,
                    @Param("operatorName") String operatorName);

    /** 批量撤回，items 每项含 workspaceId / viewId */
    int batchRevokeShare(@Param("items") List<Map<String, String>> items,
                         @Param("operatorUid") Long operatorUid,
                         @Param("operatorName") String operatorName);

    /** 撤回后给分享人留一条站内信 */
    int insertNotification(@Param("workspaceId") String workspaceId,
                           @Param("notificationType") String notificationType,
                           @Param("payload") String payload,
                           @Param("recipientUid") Long recipientUid);

    /** 新建分享，返回新生成的 view_id */
    String createShare(@Param("workspaceId") String workspaceId,
                       @Param("publishName") String publishName,
                       @Param("publishedBy") Long publishedBy);

    /** 撤回记录列表 */
    List<Map<String, Object>> selectRevocationList();

    /** 撤回记录统计 */
    Map<String, Object> selectRevokeStats();

    /** 新建分享时的下拉选项：工作区 */
    List<Map<String, Object>> selectWorkspaceOptions();

    /** 新建分享时的下拉选项：分享人 */
    List<Map<String, Object>> selectUserOptions();
}
