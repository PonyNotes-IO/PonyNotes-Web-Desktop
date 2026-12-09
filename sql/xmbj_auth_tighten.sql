-- ============================================================================
-- 用户域/会员域 接口鉴权收口用的菜单权限补齐（第 17 个模块）
--
-- 背景：/xmbj/** 下 38 个接口原先没有 @PreAuthorize，任何登录后台的账号都能调用，
--       包括「新增管理员」「改角色菜单」「手动开通会员」这类提权/写资金的动作。
--       代码侧已按菜单 perms 补注解，本脚本补齐缺失的 perms 并收回普通角色的提权面。
--
-- 幂等：重复执行结果一致。
-- 执行后需要重新登录（RuoYi 登录时才把 perms 装进 token 的权限集）。
-- ============================================================================

/* ------------------- 1. 数据看板原本没有 perms，补一个 ------------------- */
-- 菜单已有的角色会自动获得该 perm（权限集是按已授菜单的 perms 拼出来的），无需再插 sys_role_menu。
update sys_menu set perms = 'xmbj:dashboard:view', update_time = now() where menu_id = 1153;

/* ------------- 2. 会员列表补按钮级 perms（续费 / 关闭 / 手动开通） ------------- */
delete from sys_menu where menu_id in (1180, 1181, 1182);

insert into sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache,
                      menu_type, visible, status, perms, icon, create_by, create_time, remark)
values (1180, '会员续费', 1157, 1, '', '', 1, 0, 'F', 0, 0, 'xmbj:member:renew', '#', 'admin', now(), ''),
       (1181, '关闭会员', 1157, 2, '', '', 1, 0, 'F', 0, 0, 'xmbj:member:cancel', '#', 'admin', now(), ''),
       (1182, '手动开通', 1157, 3, '', '', 1, 0, 'F', 0, 0, 'xmbj:member:open', '#', 'admin', now(), '');

-- 普通角色保留会员运维能力（是否该给，见文档待决策项），否则上线即 403
insert ignore into sys_role_menu (role_id, menu_id) values (2, 1180), (2, 1181), (2, 1182);

/* -------- 3. 收回普通角色的提权面：管理员 / 角色权限 / 菜单管理 及其按钮 -------- */
-- 只收回「能改权限模型」的三组；字典、参数、部门、岗位、监控、日志保留（属产品取舍，见文档）。
delete from sys_role_menu where role_id = 2 and menu_id in (
    100, 1000, 1001, 1002, 1003, 1004, 1005, 1006,
    101, 1007, 1008, 1009, 1010, 1011,
    102, 1012, 1013, 1014, 1015
);

/* ------------------------------ 4. 校验 ------------------------------ */
select m.menu_id, m.menu_name, m.menu_type, m.perms, m.parent_id
  from sys_menu m
 where m.menu_id in (1153, 1157, 1180, 1181, 1182)
 order by m.menu_id;

select count(*) as `角色2_剩余菜单数` from sys_role_menu where role_id = 2;
