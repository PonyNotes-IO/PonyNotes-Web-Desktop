-- 资金分组对齐后台原型：充值列表(#/recharges) + 资金流水(#/flows) + 订单管理(#/orders)
-- 资金分组 1149 已存在，其下原有「订单管理」1154（component=system/order/index），本次改为 finance/order/index

-- 1) 充值列表
delete from sys_menu where menu_id = 1158;
insert into sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
values
  (1158, '充值列表', 1149, 1, 'recharges', 'finance/rechargeList/index', '', 1, 0, 'C', '0', '0', 'xmbj:finance:recharge', 'money', 'admin', now(), '', null, '充值订单、支付渠道、到账状态与退款');

-- 2) 资金流水
delete from sys_menu where menu_id = 1159;
insert into sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
values
  (1159, '资金流水', 1149, 2, 'flows', 'finance/flow/index', '', 1, 0, 'C', '0', '0', 'xmbj:finance:flow', 'list', 'admin', now(), '', null, '充值、消费、退款、开通会员的每笔余额变动');

-- 3) 订单管理：换到 finance 目录并排第三
update sys_menu
   set menu_name = '订单管理', order_num = 3,
       path = 'orders', component = 'finance/order/index',
       perms = 'xmbj:finance:order',
       remark = '业务订单、状态变更与售后记录'
 where menu_id = 1154;

-- 校验
select menu_id, parent_id, menu_name, path, component, perms, order_num
  from sys_menu
 where parent_id = 1149
 order by order_num;
