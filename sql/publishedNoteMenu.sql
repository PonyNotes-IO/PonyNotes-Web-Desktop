-- 发布笔记管理 菜单与权限
-- 目标库：MySQL（若依 master 库 ponynote）
-- 父菜单：1061 小马笔记
-- 说明：先删除再插入，保证可重复执行

DELETE FROM sys_menu WHERE menu_id IN (1142, 1143, 1144, 1145);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
VALUES (1142, '发布笔记管理', 1061, 7, 'publishedNote', 'xmbj/publishedNote/index', '', 1, 0, 'C', '0', '0', 'xmbj:publishedNote:list', 'documentation', 'admin', NOW(), '', NULL, '发布笔记内容审核与下架管理');

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
VALUES (1143, '发布笔记审核', 1142, 1, '', '', '', 1, 0, 'F', '0', '0', 'xmbj:publishedNote:audit', '#', 'admin', NOW(), '', NULL, '');

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
VALUES (1144, '发布笔记下架', 1142, 2, '', '', '', 1, 0, 'F', '0', '0', 'xmbj:publishedNote:offline', '#', 'admin', NOW(), '', NULL, '');

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
VALUES (1145, '发布笔记恢复', 1142, 3, '', '', '', 1, 0, 'F', '0', '0', 'xmbj:publishedNote:restore', '#', 'admin', NOW(), '', NULL, '');
