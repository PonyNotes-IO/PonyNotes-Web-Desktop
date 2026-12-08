-- 用户模块：由「登录记录 / 登录概况 / 第三方绑定」三页收敛为「用户列表 / 登录详情」两页
-- 对齐后台原型 #/users 与 #/logins

START TRANSACTION;

-- 1. 1124 改为「用户列表」
UPDATE sys_menu
   SET menu_name = '用户列表',
       path = 'list',
       component = 'system/userList/index',
       perms = 'system:userList:list',
       icon = 'user',
       order_num = 1
 WHERE menu_id = 1124;

-- 2. 1130 改为「登录详情」
UPDATE sys_menu
   SET menu_name = '登录详情',
       path = 'logins',
       component = 'system/loginDetail/index',
       perms = 'system:loginDetail:list',
       icon = 'logininfor',
       order_num = 2
 WHERE menu_id = 1130;

-- 3. 下线第三方绑定页（1136 及其按钮 1137-1141）
DELETE FROM sys_role_menu WHERE menu_id IN (1136, 1137, 1138, 1139, 1140, 1141);
DELETE FROM sys_menu WHERE menu_id IN (1137, 1138, 1139, 1140, 1141, 1136);

-- 4. 清理旧页面的按钮权限（新页面只有列表，没有增删改）
DELETE FROM sys_role_menu WHERE menu_id BETWEEN 1125 AND 1129;
DELETE FROM sys_role_menu WHERE menu_id BETWEEN 1131 AND 1135;
DELETE FROM sys_menu WHERE menu_id BETWEEN 1125 AND 1129;
DELETE FROM sys_menu WHERE menu_id BETWEEN 1131 AND 1135;

COMMIT;
