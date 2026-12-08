-- 会员分组对齐后台原型：会员列表 + 会员套餐；订阅补充包移到「系统」分组
-- 原型侧栏：会员 → 会员列表(#/members)、会员套餐(#/plans)

-- 1) 订阅套餐 → 会员套餐（名称对齐原型，路由不变 /member/plans）
update sys_menu
   set menu_name = '会员套餐', order_num = 2
 where menu_id = 1093;

-- 2) 新增「会员列表」，排在会员分组第一位
delete from sys_menu where menu_id = 1157;
insert into sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
values
  (1157, '会员列表', 1148, 1, 'members', 'system/memberList/index', '', 1, 0, 'C', '0', '0', 'xmbj:member:list', 'user', 'admin', now(), '', null, '会员开通、续费、有效期与状态管理');

-- 3) 订阅补充包移出会员分组，挂到「系统」分组下
update sys_menu
   set parent_id = 1152, order_num = 9
 where menu_id = 1099;

-- 校验
select menu_id, parent_id, menu_name, path, component, perms, order_num
  from sys_menu
 where parent_id in (1148, 1152)
 order by parent_id, order_num;
