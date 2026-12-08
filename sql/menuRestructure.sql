-- ============================================================
-- 侧栏菜单按原型重组：概览 / 用户 / 会员 / 资金 / 文档 / 权限 / 系统
--
-- 原则：
--   1. 保留原有 menu_id 与 perms，不影响角色授权与接口鉴权
--   2. 只改 parent_id / path / order_num（个别改展示名）
--   3. 「权限」分组复用 system 作为路径段，管理员/角色/菜单等页面 URL 保持不变
--   4. 原「系统管理」「小马笔记」两个容器目录搬迁后清空，直接删除
--   5. 订单管理、充值记录、存储监控、数据看板这四项此前没有菜单入口，本次补上
-- ============================================================

-- 清掉上一次执行可能残留的新增项，保证可重复执行
DELETE FROM sys_menu WHERE menu_id IN (1146,1147,1148,1149,1150,1151,1152,1153,1154,1155,1156);

-- ---------- 一级分组 ----------
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
                      is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, remark)
VALUES
(1146, '概览', 0, 1, 'overview', '', NULL, '', 1, 0, 'M', '0', '0', '', 'dashboard',     'admin', now(), '经营概览'),
(1147, '用户', 0, 2, 'user',     '', NULL, '', 1, 0, 'M', '0', '0', '', 'user',          'admin', now(), '业务用户'),
(1148, '会员', 0, 3, 'member',   '', NULL, '', 1, 0, 'M', '0', '0', '', 'star',          'admin', now(), '会员与订阅'),
(1149, '资金', 0, 4, 'fund',     '', NULL, '', 1, 0, 'M', '0', '0', '', 'money',         'admin', now(), '订单与充值'),
(1150, '文档', 0, 5, 'doc',      '', NULL, '', 1, 0, 'M', '0', '0', '', 'documentation', 'admin', now(), '内容与空间'),
(1151, '权限', 0, 6, 'system',   '', NULL, '', 1, 0, 'M', '0', '0', '', 'lock',          'admin', now(), '管理员与角色'),
(1152, '系统', 0, 7, 'sys',      '', NULL, '', 1, 0, 'M', '0', '0', '', 'system',        'admin', now(), '系统配置与日志');

-- ---------- 新增页面 ----------
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name,
                      is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, remark)
VALUES
(1153, '数据看板', 1146, 1, 'dashboard',    'index',                              NULL, '', 1, 0, 'C', '0', '0', '',                        'dashboard', 'admin', now(), ''),
(1154, '订单管理', 1149, 1, 'order',        'system/order/index',                 NULL, '', 1, 0, 'C', '0', '0', 'system:payment:list',      'shopping',  'admin', now(), ''),
(1155, '充值记录', 1149, 2, 'paymentOrder', 'system/paymentOrder/paymentOrder',   NULL, '', 1, 0, 'C', '0', '0', 'system:paymentOrder:list', 'money',     'admin', now(), ''),
(1156, '存储监控', 1152, 6, 'qiniu',        'system/qiniu/index',                 NULL, '', 1, 0, 'C', '0', '0', 'system:qiniu:query',       'upload',    'admin', now(), '');

-- ---------- 用户 ----------
UPDATE sys_menu SET parent_id = 1147, path = 'record',  order_num = 1 WHERE menu_id = 1124;
UPDATE sys_menu SET parent_id = 1147, path = 'loginProfile', order_num = 2 WHERE menu_id = 1130;
UPDATE sys_menu SET parent_id = 1147, path = 'bind',    order_num = 3 WHERE menu_id = 1136;

-- ---------- 会员 ----------
UPDATE sys_menu SET parent_id = 1148, path = 'plans',              order_num = 1 WHERE menu_id = 1093;
UPDATE sys_menu SET parent_id = 1148, path = 'subscriptionAddons', order_num = 2 WHERE menu_id = 1099;

-- ---------- 文档 ----------
UPDATE sys_menu SET parent_id = 1150, path = 'note',          order_num = 1 WHERE menu_id = 1081;
UPDATE sys_menu SET parent_id = 1150, path = 'publishedNote', order_num = 2 WHERE menu_id = 1142;
UPDATE sys_menu SET parent_id = 1150, path = 'workspace',     order_num = 3 WHERE menu_id = 1087;

-- ---------- 权限（路径段保持 system，页面 URL 不变） ----------
UPDATE sys_menu SET parent_id = 1151, menu_name = '管理员',   path = 'user', order_num = 1 WHERE menu_id = 100;
UPDATE sys_menu SET parent_id = 1151, menu_name = '角色权限', path = 'role', order_num = 2 WHERE menu_id = 101;
UPDATE sys_menu SET parent_id = 1151, path = 'menu', order_num = 3 WHERE menu_id = 102;
UPDATE sys_menu SET parent_id = 1151, path = 'dept', order_num = 4 WHERE menu_id = 103;
UPDATE sys_menu SET parent_id = 1151, path = 'post', order_num = 5 WHERE menu_id = 104;

-- ---------- 系统 ----------
UPDATE sys_menu SET parent_id = 1152, path = 'notice',       order_num = 1  WHERE menu_id = 107;
UPDATE sys_menu SET parent_id = 1152, path = 'log',          order_num = 2  WHERE menu_id = 108;
UPDATE sys_menu SET parent_id = 1152, path = 'dict',         order_num = 3  WHERE menu_id = 105;
UPDATE sys_menu SET parent_id = 1152, path = 'config',       order_num = 4  WHERE menu_id = 106;
UPDATE sys_menu SET parent_id = 1152, path = 'models',       order_num = 5  WHERE menu_id = 1118;
UPDATE sys_menu SET parent_id = 1152, path = 'appVersion',   order_num = 7  WHERE menu_id = 1111;
UPDATE sys_menu SET parent_id = 1152, path = 'downloadLink', order_num = 8  WHERE menu_id = 1105;
UPDATE sys_menu SET parent_id = 1152, path = 'monitor',      order_num = 9  WHERE menu_id = 2;
UPDATE sys_menu SET parent_id = 1152, path = 'tool',         order_num = 10 WHERE menu_id = 3;

-- ---------- 清理已搬空的旧容器 ----------
DELETE FROM sys_menu WHERE menu_id IN (1, 1061);

