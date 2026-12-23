-- 菜单对齐后台原型：侧栏 7 组、22 个二级项，与原型一一对应
--
-- 原型结构：
--   概览  数据看板
--   用户  用户列表 / 登录详情
--   会员  会员列表 / 会员套餐
--   资金  充值列表 / 资金流水 / 订单管理
--   文档  共享链接 / 撤回记录
--   权限  管理员 / 角色权限
--   系统  系统通知 / 操作日志
--
-- 处理方式统一为 visible = 1（隐藏），不删菜单行：
--   1) sys_role_menu 关联不动，现有角色不会丢权限；
--   2) 组件、接口、权限标识全部保留，页面仍可通过 URL 直达；
--   3) 恢复只需把对应 menu_id 的 visible 改回 0；
--   4) 幂等，重复执行结果一致。
--
-- 执行后需要重新登录，RuoYi 登录时才生成路由。

/* ------------------------------ 1. RuoYi 脚手架 ------------------------------ */
-- 系统监控：在线用户 / 定时任务 / 数据监控 / 服务监控 / 缓存监控 / 缓存列表
update sys_menu set visible = 1 where menu_id in (2, 109, 110, 111, 112, 113, 114);
-- 系统工具：表单构建 / 代码生成 / 系统接口
update sys_menu set visible = 1 where menu_id in (3, 115, 116, 117);
-- 日志管理目录 + 登录日志（操作日志已提到系统组，保留）
update sys_menu set visible = 1 where menu_id in (108, 501);
-- 字典管理 / 参数设置
update sys_menu set visible = 1 where menu_id in (105, 106);

/* ---------------------- 2. 业务与运维配置（原型未列出，入口收起） ---------------------- */
-- AI 模型管理 / 存储监控 / App 版本管理 / 下载链接配置 / 订阅补充包
update sys_menu set visible = 1 where menu_id in (1118, 1156, 1111, 1105, 1099);

/* ------------------------- 3. 后台基础配置（改菜单需直接改库） ------------------------- */
-- 菜单管理 / 部门管理 / 岗位管理
update sys_menu set visible = 1 where menu_id in (102, 103, 104);

/* ------------------- 4. 文档组 ------------------- */
update sys_menu set visible = 1 where menu_id in (1081, 1087);
update sys_menu set visible = 0, menu_name = '发布复核', order_num = 3 where component = 'xmbj/publishedNote/index';

/* ------------------------------ 5. 校验：与原型对照 ------------------------------ */
select p.menu_name as `分组`, m.menu_id, m.menu_name as `菜单`, m.order_num, m.path, m.component,
       case when m.visible = 0 then '▼ 显示' else '  隐藏' end as `状态`
  from sys_menu m
  join sys_menu p on p.menu_id = m.parent_id
 where m.menu_type in ('M', 'C')
   and m.parent_id in (1146, 1147, 1148, 1149, 1150, 1151, 1152)
 order by p.order_num, m.order_num;
