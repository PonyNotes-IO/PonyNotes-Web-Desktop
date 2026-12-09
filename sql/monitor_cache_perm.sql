-- 系统监控组：缓存清理权限收口 + 下线 Druid 数据监控
-- 幂等，可重复执行。

-- 1. 缓存列表页的三个清理操作原来越权：只需要 monitor:cache:list 就能清空整个 Redis。
--    拆成两个权限点：monitor:cache:remove（清理分组 / 删除单个键）、monitor:cache:all（清空全部）。
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
SELECT 1061, '缓存清理', 114, 1, '#', '', 1, 0, 'F', '0', '0', 'monitor:cache:remove', '#', 'admin', NOW(), '', NULL, '清理缓存分组与单个键'
WHERE NOT EXISTS (SELECT 1 FROM (SELECT menu_id FROM sys_menu) t WHERE t.menu_id = 1061);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
SELECT 1062, '清空全部缓存', 114, 2, '#', '', 1, 0, 'F', '0', '0', 'monitor:cache:all', '#', 'admin', NOW(), '', NULL, '清空 Redis 全部键（保留操作者会话）'
WHERE NOT EXISTS (SELECT 1 FROM (SELECT menu_id FROM sys_menu) t WHERE t.menu_id = 1062);

-- 只授给超级管理员角色；普通角色按需再开
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, m.menu_id FROM sys_menu m
WHERE m.menu_id IN (1061, 1062)
  AND NOT EXISTS (SELECT 1 FROM (SELECT role_id, menu_id FROM sys_role_menu) t WHERE t.role_id = 1 AND t.menu_id = m.menu_id);

-- 2. 下线「数据监控」(Druid 控制台)：statViewServlet 已默认关闭，
--    页面 iframe 打开是 404，菜单留着只会点出空白页。
DELETE FROM sys_role_menu WHERE menu_id = 111;
DELETE FROM sys_menu WHERE menu_id = 111;

-- 复核
SELECT menu_id, menu_name, parent_id, perms FROM sys_menu WHERE menu_id IN (109, 110, 112, 113, 114, 1061, 1062) ORDER BY menu_id;
