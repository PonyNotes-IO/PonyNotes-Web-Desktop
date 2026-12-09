-- 系统通知 + 操作日志（对齐后台原型 #/notices、#/oplog）
--
-- 一、扩展 sys_notice：原型比 RuoYi 原生公告多了「类型 / 展示位置 / 推送对象 /
--     发布状态 / 阅读率 / 发布时间 / 摘要」，全部以新增列表达，原有字段不动，
--     RuoYi 原生公告接口仍可正常读写。
-- 二、菜单：107「通知公告」改为「系统通知」；500「操作日志」挂到系统组（1152）
--     并与 108 日志管理并列，指向新的原型风格页面。
--
-- 只执行一次（列不存在时执行）。执行后需要重新登录，RuoYi 登录时才生成路由。

/* ------------------------------ 1. 表结构 ------------------------------ */

alter table sys_notice
  add column notice_kind  varchar(20)  not null default 'system'    comment '通知类型 system 系统公告 / version 版本更新 / promo 营销活动 / maintain 维护通知' after notice_type,
  add column position     varchar(32)  not null default 'popup_msg' comment '展示位置 popup_msg 弹窗+消息中心 / banner 顶部横幅 / msg 消息中心列表 / popup 弹窗通知' after notice_kind,
  add column target       varchar(32)  not null default 'all'       comment '推送对象 all 全部用户 / member 会员用户 / non_member 非会员用户' after position,
  add column publish_state varchar(16) not null default 'draft'     comment '发布状态 draft 草稿 / published 已发布 / offline 已下线' after target,
  add column read_rate    decimal(5,1) null                          comment '阅读率（%），APP 端回填，未回填显示 —' after publish_state,
  add column read_count   int          not null default 0            comment '阅读数' after read_rate,
  add column publish_time datetime     null                          comment '发布时间' after read_count,
  add column summary      varchar(255) null                          comment '列表摘要，留空由正文自动截取' after notice_content;

-- 通知标题/正文可能带 emoji（4 字节），表要按 utf8mb4 存，否则插入直接报 1366
alter table sys_notice convert to character set utf8mb4 collate utf8mb4_general_ci;

/* ------------------------------ 2. 菜单 ------------------------------ */

-- 通知公告 → 系统通知
update sys_menu
   set menu_name = '系统通知',
       component = 'system/notice/index',
       order_num = 1
 where menu_id = 107;

-- 按钮文案跟着改，「公告」→「通知」
update sys_menu set menu_name = '通知查询' where menu_id = 1035;
update sys_menu set menu_name = '通知新增' where menu_id = 1036;
update sys_menu set menu_name = '通知修改' where menu_id = 1037;
update sys_menu set menu_name = '通知删除' where menu_id = 1038;

-- 操作日志：从「日志管理」目录提到系统组，和系统通知并列，指向新页面
update sys_menu
   set menu_name = '操作日志',
       parent_id = 1152,
       component = 'system/operlog/index',
       order_num = 2
 where menu_id = 500;

-- 日志管理目录顺延，继续承载「登录日志」
update sys_menu set order_num = 3 where menu_id = 108;

-- 原来只绑了 500 的角色，需要补上系统组 1152，否则提到新父级后菜单不显示
insert ignore into sys_role_menu (role_id, menu_id)
select distinct rm.role_id, 1152
  from sys_role_menu rm
 where rm.menu_id = 500;

/* ------------------------------ 3. 清理示例数据 ------------------------------ */

-- RuoYi 自带的 2018 示例公告（标题在库里即为乱码），与业务无关，清掉
delete from sys_notice where notice_title like '%2018-07-01%';

/* ------------------------------ 4. 校验 ------------------------------ */

select menu_id, menu_name, parent_id, order_num, path, component
  from sys_menu
 where menu_id in (107, 108, 500, 501)
 order by parent_id, order_num;

show columns from sys_notice;
