-- 权限分组：管理员 + 角色权限（对齐后台原型 #/admins、#/roles）
--
-- 复用 RuoYi 原有的两个菜单位：
--   100 管理员   （原 system/user/index）→ system/adminList/index
--   101 角色权限 （原 system/role/index）→ system/roleList/index
-- 原来挂在权限组下的「菜单管理 / 部门管理 / 岗位管理」挪到系统组，权限组只留这两页。
--
-- 执行后需退出重新登录（RuoYi 登录时才生成路由）。

update sys_menu
   set menu_name = '管理员',
       component = 'system/adminList/index',
       order_num = 1
 where menu_id = 100;

update sys_menu
   set menu_name = '角色权限',
       component = 'system/roleList/index',
       order_num = 2
 where menu_id = 101;

-- 菜单管理 / 部门管理 / 岗位管理 归入系统组（1152）
update sys_menu set parent_id = 1152, order_num = 12 where menu_id = 102;
update sys_menu set parent_id = 1152, order_num = 13 where menu_id = 103;
update sys_menu set parent_id = 1152, order_num = 14 where menu_id = 104;

-- 校验
select menu_id, menu_name, parent_id, order_num, path, component
  from sys_menu
 where parent_id in (1151, 1152)
 order by parent_id, order_num;
