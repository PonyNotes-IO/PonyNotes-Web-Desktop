package com.ruoyi.system.mapper;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Param;

/**
 * 权限模块（后台主库 MySQL）：
 *   管理员 —— sys_user + sys_user_role + sys_role，即「谁能进后台、各自什么角色」；
 *   角色权限 —— sys_role + sys_role_menu + sys_menu，即「每个角色能看到哪些菜单、能做哪些操作」。
 *
 * 全部读写真实表，不造数据；RuoYi 的状态口径保持不变（status 0 正常 / 1 停用，del_flag 0 存在 / 2 删除）。
 *
 * 【注意】本接口必须放在 com.ruoyi.system.mapper 而不是 com.ruoyi.xmbj.mapper。
 * 项目里的 DynamicDataSourceInterceptor 按「语句 id 是否含 xmbj」决定数据源：
 *   含 xmbj → SLAVE（PostgreSQL）；否则 → MASTER（MySQL）。
 * 权限表在 MySQL 主库，放到 xmbj 包下会把写操作打到 PG，报 relation "sys_role_menu" does not exist。
 */
public interface AdminAuthMapper
{
    /* ------------------------------ 管理员 ------------------------------ */

    /** 管理员列表：账号 / 姓名 / 角色（多角色用 / 拼接）/ 状态 / 创建时间 / 最近登录 */
    List<Map<String, Object>> selectAdminList(@Param("keyword") String keyword,
                                              @Param("status") String status);

    /** 管理员概览：账号总数 / 启用 / 停用 / 角色数 / 角色绑定数 */
    Map<String, Object> selectAdminStats(@Param("keyword") String keyword,
                                         @Param("status") String status);

    /** 账号是否存在（新增时查重） */
    int countByUserName(@Param("userName") String userName);

    /** 新增后台账号 */
    int insertAdmin(Map<String, Object> admin);

    /** 改状态：0 正常 / 1 停用 */
    int updateAdminStatus(@Param("userId") Long userId, @Param("status") String status);

    /** 清空某账号的角色绑定 */
    int deleteUserRoles(@Param("userId") Long userId);

    /** 绑定一个角色 */
    int insertUserRole(@Param("userId") Long userId, @Param("roleId") Long roleId);

    /* ------------------------------ 角色权限 ------------------------------ */

    /** 角色列表：角色名 / 成员数 / 菜单数 / 权限摘要用到的分组名与操作权限串 */
    List<Map<String, Object>> selectRoleList(@Param("keyword") String keyword);

    /** 角色概览：角色数 / 已绑定成员的账号数 / 无成员角色数 */
    Map<String, Object> selectRoleStats();

    /** 角色已勾选的菜单（含按钮） */
    List<Long> selectRoleMenuIds(@Param("roleId") Long roleId);

    /** 清空角色菜单 */
    int deleteRoleMenus(@Param("roleId") Long roleId);

    /** 给角色挂一个菜单/按钮 */
    int insertRoleMenu(@Param("roleId") Long roleId, @Param("menuId") Long menuId);

    /** 角色成员列表 */
    List<Map<String, Object>> selectRoleMembers(@Param("roleId") Long roleId);

    /** 角色是否重名 */
    int countByRoleName(@Param("roleName") String roleName, @Param("roleKey") String roleKey);

    /** 新建角色，回填 roleId */
    int insertRole(Map<String, Object> role);

    /** 角色启停：0 正常 / 1 停用 */
    int updateRoleStatus(@Param("roleId") Long roleId, @Param("status") String status);

    /** 菜单全量（用于权限树的扁平数据，Java 侧组装成树） */
    List<Map<String, Object>> selectAllMenus();
}
