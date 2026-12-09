-- ============================================================
-- 系统工具组权限收口（幂等，可重复执行）
--
-- 背景：sys_menu 里「表单构建 / 代码生成 / 系统接口」三个页面都是 visible=1（侧栏隐藏），
-- 但「普通角色」(role_key = 'common') 拿到了全部 9 个 tool:* 权限点，
-- 包括 tool:gen:code（下载源码）、tool:gen:import（导入任意库表）、tool:gen:remove。
-- 隐藏菜单只是看不见入口，持有 token 直接调接口一样能用。
--
-- 处理：
--   1) 从普通角色收回所有 tool:% 权限
--   2) 停用三个菜单（status=1），保留菜单记录避免 sys_role_menu 悬空
--
-- 超管走 @ss.hasPermi 的 admin 短路，不受影响。
-- 如需重新启用代码生成：把 menu 116 的 status 改回 0，并恢复前端 views/tool 与 /tool/gen-edit 路由。
-- ============================================================

-- 1) 收回普通角色的工具组权限
delete rm
  from sys_role_menu rm
  join sys_role r on r.role_id = rm.role_id
  join sys_menu m on m.menu_id = rm.menu_id
 where r.role_key = 'common'
   and m.perms like 'tool:%';

-- 2) 停用三个工具菜单 + 其父目录「系统工具」(menu_id = 3)
--    子菜单全停用后父目录仍会出现在 getRouters 里，形成空的「系统工具」节点，一并停用。
update sys_menu
   set status = 1
 where menu_id in (3, 115, 116, 117)
   and status = 0;

-- 校验输出
select m.menu_id, m.menu_name, m.perms, m.status,
       (select group_concat(rm.role_id) from sys_role_menu rm where rm.menu_id = m.menu_id) as roles
  from sys_menu m
 where m.perms like 'tool:%'
 order by m.menu_id;
