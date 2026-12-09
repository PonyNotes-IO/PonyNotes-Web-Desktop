-- ============================================================
-- 日志管理组：权限收口（可重复执行）
-- 背景：
--   1) 后台「操作日志」页（原型 #/oplog）只提供 查询 / 导出，没有任何删除入口，
--      但 RuoYi 原生的 DELETE /monitor/operlog/{ids} 与 /monitor/operlog/clean 仍在，
--      权限点 monitor:operlog:remove 原本授予了「普通角色」，等于给了接口级删审计日志的能力。
--   2) 审计日志的删除只应留给超级管理员，普通角色保留 查询(1039) + 导出(1041)。
-- 处理：从「普通角色」(role_id = 2) 收回删除类权限：
--       1040 操作删除 monitor:operlog:remove
--       1043 登录删除 monitor:logininfor:remove
--       查询 / 导出 / 账户解锁 保留。
-- ============================================================

delete rm
  from sys_role_menu rm
  join sys_role r on r.role_id = rm.role_id
  join sys_menu m on m.menu_id = rm.menu_id
 where r.role_key = 'common'
   and m.perms in ('monitor:operlog:remove', 'monitor:logininfor:remove');

-- 核对：普通角色还剩哪些日志相关权限
select r.role_key, m.menu_id, m.menu_name, m.perms
  from sys_role r
  join sys_role_menu rm on rm.role_id = r.role_id
  join sys_menu m on m.menu_id = rm.menu_id
 where r.role_key = 'common'
   and m.perms like 'monitor:%log%'
 order by m.menu_id;
