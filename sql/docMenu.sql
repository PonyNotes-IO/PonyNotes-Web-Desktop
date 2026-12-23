-- 文档分组补齐：共享链接 + 撤回记录
-- 原型侧栏：文档 → 共享链接(#/shares)、撤回记录(#/revokelog)
-- 先在 Cloud 完成 20261223000000_publish_history.sql 迁移。

-- 1) 共享链接
delete from sys_menu where menu_id = 1160;
insert into sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
values
  (1160, '共享链接', 1150, 1, 'shares', 'doc/shareLink/index', '', 1, 0, 'C', '0', '0', 'xmbj:share:list', 'link', 'admin', now(), '', null, '分享记录、内容查看与撤回');

-- 2) 撤回记录
delete from sys_menu where menu_id = 1161;
insert into sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
values
  (1161, '撤回记录', 1150, 2, 'revokelog', 'doc/revokeLog/index', '', 1, 0, 'C', '0', '0', 'xmbj:share:revoke', 'history', 'admin', now(), '', null, '客户端与后台撤回留痕');

-- 保留原有角色授权，不给普通分享管理员额外审核权限。
update sys_menu set visible = 0, menu_name = '发布复核', parent_id = 1150, order_num = 3
 where component = 'xmbj/publishedNote/index';

-- 校验
select menu_id, parent_id, menu_name, path, component, perms, order_num
  from sys_menu
 where parent_id = 1150
 order by order_num;
