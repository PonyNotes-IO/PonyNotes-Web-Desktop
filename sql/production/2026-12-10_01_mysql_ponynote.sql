-- ============================================================================
-- 生产库变更脚本 · MySQL（RuoYi 后台库，库名通常为 ponynote）
-- 版本：2026-12-10 ／ 对应代码提交 97e1b6e7（第 25 个模块）
--
-- 适用范围：把生产 MySQL 库补齐到与测试服一致的状态。内容只有四类：
--   1) 表结构：sys_notice 扩展列、qiniu_capacity_history 建表
--   2) 权限数据：安全巡检期间做的权限收口（用户域 / 日志 / 工具 / 缓存 / Druid）
--   3) 菜单对齐：系统通知更名、操作日志挂到系统组（仅当目标父级存在时执行）
--   4) 数据清理：RuoYi 自带示例公告、通知演示数据
--
-- 设计原则：
--   * 全部幂等。每一步都先判断存在性，重复执行结果一致、不报错。
--   * 不写库名。所有 information_schema 判断用 DATABASE()，执行前先 `use 你的库`。
--   * 不含 DROP TABLE / DROP DATABASE。原 sql/qiniuCapacityHistory.sql 首行是
--     `drop table if exists`，直接搬到生产会清空容量历史，这里已改为 IF NOT EXISTS。
--   * 不覆盖生产已有数据。菜单用 NOT EXISTS 插入，不用 DELETE + INSERT。
--
-- 执行方式（在数据库主机上）：
--     mysql -u root -p 你的库名 < 2026-12-10_01_mysql_ponynote.sql | tee prod_mysql_$(date +%F).log
-- 或进入 mysql 客户端后： use ponynote; source 2026-12-10_01_mysql_ponynote.sql;
--
-- 执行前务必：
--     mysqldump -u root -p 你的库名 sys_notice sys_menu sys_role sys_role_menu sys_dict_type sys_dict_data \
--       > prod_backup_$(date +%F).sql
--
-- 执行后务必：
--     1. 重新登录后台（RuoYi 只在登录时把 perms 装进 token，不重登权限不生效）
--     2. 前端静态包与 ruoyi-admin.jar 必须是同一批部署的版本，见 README
-- ============================================================================

SET NAMES utf8mb4;


-- ============================================================================
-- 第 0 段 · 体检（只读，不改任何东西）
-- 先看清生产处于哪个版本，再决定后面哪几段需要跑。
-- ============================================================================

SELECT '--- 0.1 版本与库 ---' AS `section`;
SELECT VERSION() AS `mysql_version`, DATABASE() AS `current_db`, @@character_set_database AS `db_charset`;

SELECT '--- 0.2 核心表行数 ---' AS `section`;
SELECT 'sys_menu' AS `table`, COUNT(*) AS `rows` FROM sys_menu
UNION ALL SELECT 'sys_notice', COUNT(*) FROM sys_notice
UNION ALL SELECT 'sys_role', COUNT(*) FROM sys_role
UNION ALL SELECT 'sys_role_menu', COUNT(*) FROM sys_role_menu;

SELECT '--- 0.3 角色清单（脚本按 role_key 匹配，不写死 role_id） ---' AS `section`;
SELECT role_id, role_name, role_key, status FROM sys_role ORDER BY role_id;

SELECT '--- 0.4 sys_notice 现有列（旧库只有 RuoYi 原生 9 列） ---' AS `section`;
SELECT column_name, column_type, is_nullable, column_default
  FROM information_schema.columns
 WHERE table_schema = DATABASE() AND table_name = 'sys_notice'
 ORDER BY ordinal_position;

SELECT '--- 0.5 关键菜单是否存在（缺哪个，对应段落会自动跳过） ---' AS `section`;
SELECT m.menu_id, m.menu_name, m.parent_id, m.perms, m.visible, m.status,
       CASE WHEN m.menu_id IS NULL THEN '缺失' ELSE '存在' END AS `state`
  FROM (SELECT 3 AS menu_id UNION ALL SELECT 105 UNION ALL SELECT 107 UNION ALL SELECT 111
        UNION ALL SELECT 115 UNION ALL SELECT 116 UNION ALL SELECT 117 UNION ALL SELECT 500
        UNION ALL SELECT 1146 UNION ALL SELECT 1152 UNION ALL SELECT 1153 UNION ALL SELECT 1157
        UNION ALL SELECT 1180 UNION ALL SELECT 1061) k
  LEFT JOIN sys_menu m ON m.menu_id = k.menu_id
 ORDER BY k.menu_id;


-- ============================================================================
-- 第 1 段 · sys_notice 扩展列（8 列，逐列判断）
--
-- 后台「系统通知」页用到 notice_kind / target / publish_state / read_rate /
-- read_count / publish_time / summary；position 已从界面移除，但字段必须存在——
-- 后端 doSave 固定往这一列写 'popup_msg'，缺列会直接 SQL 报错导致新建通知 500。
-- ============================================================================

SELECT '--- 1. sys_notice 扩展列 ---' AS `section`;

SET @has := (SELECT COUNT(*) FROM information_schema.columns
              WHERE table_schema = DATABASE() AND table_name = 'sys_notice' AND column_name = 'notice_kind');
SET @ddl := IF(@has = 0,
  'ALTER TABLE sys_notice ADD COLUMN `notice_kind` varchar(20) NOT NULL DEFAULT ''system'' COMMENT ''通知类型 system 系统公告 / version 版本更新 / promo 营销活动 / maintain 维护通知'' AFTER `notice_type`',
  'DO 0');
PREPARE st FROM @ddl; EXECUTE st; DEALLOCATE PREPARE st;

SET @has := (SELECT COUNT(*) FROM information_schema.columns
              WHERE table_schema = DATABASE() AND table_name = 'sys_notice' AND column_name = 'position');
SET @ddl := IF(@has = 0,
  'ALTER TABLE sys_notice ADD COLUMN `position` varchar(32) NOT NULL DEFAULT ''popup_msg'' COMMENT ''展示位置（界面已下线，保留字段占位，见部署文档第 32 章）'' AFTER `notice_kind`',
  'DO 0');
PREPARE st FROM @ddl; EXECUTE st; DEALLOCATE PREPARE st;

SET @has := (SELECT COUNT(*) FROM information_schema.columns
              WHERE table_schema = DATABASE() AND table_name = 'sys_notice' AND column_name = 'target');
SET @ddl := IF(@has = 0,
  'ALTER TABLE sys_notice ADD COLUMN `target` varchar(32) NOT NULL DEFAULT ''all'' COMMENT ''推送对象 all 全部用户 / member 会员用户 / non_member 非会员用户'' AFTER `position`',
  'DO 0');
PREPARE st FROM @ddl; EXECUTE st; DEALLOCATE PREPARE st;

SET @has := (SELECT COUNT(*) FROM information_schema.columns
              WHERE table_schema = DATABASE() AND table_name = 'sys_notice' AND column_name = 'publish_state');
SET @ddl := IF(@has = 0,
  'ALTER TABLE sys_notice ADD COLUMN `publish_state` varchar(16) NOT NULL DEFAULT ''draft'' COMMENT ''发布状态 draft 草稿 / published 已发布 / offline 已下线'' AFTER `target`',
  'DO 0');
PREPARE st FROM @ddl; EXECUTE st; DEALLOCATE PREPARE st;

SET @has := (SELECT COUNT(*) FROM information_schema.columns
              WHERE table_schema = DATABASE() AND table_name = 'sys_notice' AND column_name = 'read_rate');
SET @ddl := IF(@has = 0,
  'ALTER TABLE sys_notice ADD COLUMN `read_rate` decimal(5,1) NULL COMMENT ''阅读率（%），当前无写入方，永远显示 —'' AFTER `publish_state`',
  'DO 0');
PREPARE st FROM @ddl; EXECUTE st; DEALLOCATE PREPARE st;

SET @has := (SELECT COUNT(*) FROM information_schema.columns
              WHERE table_schema = DATABASE() AND table_name = 'sys_notice' AND column_name = 'read_count');
SET @ddl := IF(@has = 0,
  'ALTER TABLE sys_notice ADD COLUMN `read_count` int NOT NULL DEFAULT 0 COMMENT ''阅读数'' AFTER `read_rate`',
  'DO 0');
PREPARE st FROM @ddl; EXECUTE st; DEALLOCATE PREPARE st;

SET @has := (SELECT COUNT(*) FROM information_schema.columns
              WHERE table_schema = DATABASE() AND table_name = 'sys_notice' AND column_name = 'publish_time');
SET @ddl := IF(@has = 0,
  'ALTER TABLE sys_notice ADD COLUMN `publish_time` datetime NULL COMMENT ''发布时间'' AFTER `read_count`',
  'DO 0');
PREPARE st FROM @ddl; EXECUTE st; DEALLOCATE PREPARE st;

SET @has := (SELECT COUNT(*) FROM information_schema.columns
              WHERE table_schema = DATABASE() AND table_name = 'sys_notice' AND column_name = 'summary');
SET @ddl := IF(@has = 0,
  'ALTER TABLE sys_notice ADD COLUMN `summary` varchar(255) NULL COMMENT ''列表摘要，留空由正文自动截取'' AFTER `notice_content`',
  'DO 0');
PREPARE st FROM @ddl; EXECUTE st; DEALLOCATE PREPARE st;

-- utf8mb4：通知标题/正文常带 emoji（4 字节），旧表若是 utf8 会直接报 1366。
-- 只在确实不是 utf8mb4 时执行；该语句会重建表，通知表通常很小。
SET @notmb4 := (SELECT COUNT(*) FROM information_schema.columns
                 WHERE table_schema = DATABASE() AND table_name = 'sys_notice'
                   AND column_name = 'notice_title'
                   AND (character_set_name IS NULL OR character_set_name <> 'utf8mb4'));
SET @ddl := IF(@notmb4 > 0,
  'ALTER TABLE sys_notice CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci',
  'DO 0');
PREPARE st FROM @ddl; EXECUTE st; DEALLOCATE PREPARE st;


-- ============================================================================
-- 第 2 段 · qiniu_capacity_history 建表（只建不改，绝不 DROP）
--
-- 该表由定时任务按月写入真实容量，函数是 INSERT ... ON DUPLICATE KEY UPDATE，
-- 所以 record_date 必须有唯一键，否则每次跑都会重复插入。
-- ============================================================================

SELECT '--- 2. qiniu_capacity_history ---' AS `section`;

CREATE TABLE IF NOT EXISTS qiniu_capacity_history (
  history_id    bigint(20)    NOT NULL AUTO_INCREMENT COMMENT '历史记录ID',
  record_date   date          NOT NULL                COMMENT '记录日期',
  capacity_bytes bigint(20)   DEFAULT 0               COMMENT '容量（字节）',
  capacity_tb   decimal(10,2) DEFAULT 0.00            COMMENT '容量（TB）',
  file_count    bigint(20)    DEFAULT 0               COMMENT '文件数量',
  usage_rate    decimal(5,2)  DEFAULT 0.00            COMMENT '使用率（%）',
  create_time   datetime      DEFAULT NULL            COMMENT '创建时间',
  PRIMARY KEY (history_id),
  UNIQUE KEY uk_record_date (record_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='七牛云容量历史记录表';


-- ============================================================================
-- 第 3 段 · 用户域 / 会员域权限收口（对应 sql/xmbj_auth_tighten.sql）
--
-- 背景：/xmbj/** 下 38 个接口原先没有 @PreAuthorize，任何登录后台的账号都能调，
-- 含「新增管理员」「改角色菜单」「手动开通会员」。代码侧已补注解，本段补权限数据。
-- ============================================================================

SELECT '--- 3. 用户域权限 ---' AS `section`;

-- 3.1 数据看板补 perms（角色权限集是按已授菜单的 perms 拼出来的，无需再插 sys_role_menu）
UPDATE sys_menu SET perms = 'xmbj:dashboard:view', update_time = NOW()
 WHERE menu_id = 1153 AND (perms IS NULL OR perms = '');

-- 3.2 会员三个按钮级权限点。用 NOT EXISTS 而非先删后插，避免覆盖生产上同 ID 的其他菜单。
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache,
                      menu_type, visible, status, perms, icon, create_by, create_time, remark)
SELECT 1180, '会员续费', 1157, 1, '', '', 1, 0, 'F', '0', '0', 'xmbj:member:renew', '#', 'admin', NOW(), ''
 WHERE NOT EXISTS (SELECT 1 FROM (SELECT menu_id FROM sys_menu) t WHERE t.menu_id = 1180)
   AND EXISTS (SELECT 1 FROM (SELECT menu_id FROM sys_menu) t2 WHERE t2.menu_id = 1157);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache,
                      menu_type, visible, status, perms, icon, create_by, create_time, remark)
SELECT 1181, '关闭会员', 1157, 2, '', '', 1, 0, 'F', '0', '0', 'xmbj:member:cancel', '#', 'admin', NOW(), ''
 WHERE NOT EXISTS (SELECT 1 FROM (SELECT menu_id FROM sys_menu) t WHERE t.menu_id = 1181)
   AND EXISTS (SELECT 1 FROM (SELECT menu_id FROM sys_menu) t2 WHERE t2.menu_id = 1157);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache,
                      menu_type, visible, status, perms, icon, create_by, create_time, remark)
SELECT 1182, '手动开通', 1157, 3, '', '', 1, 0, 'F', '0', '0', 'xmbj:member:open', '#', 'admin', NOW(), ''
 WHERE NOT EXISTS (SELECT 1 FROM (SELECT menu_id FROM sys_menu) t WHERE t.menu_id = 1182)
   AND EXISTS (SELECT 1 FROM (SELECT menu_id FROM sys_menu) t2 WHERE t2.menu_id = 1157);

-- 3.3 普通角色保留会员运维能力（不给会立即 403）。是否该给属产品取舍，见文档。
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
  FROM sys_role r
  JOIN sys_menu m ON m.menu_id IN (1180, 1181, 1182)
 WHERE r.role_key = 'common';

-- 3.4 收回普通角色的提权面：管理员账号 / 角色权限 / 菜单管理三组及其按钮。
--     这三组能直接改权限模型，普通角色持有即可自我提权（文档第 26 章）。
DELETE FROM sys_role_menu
 WHERE role_id IN (SELECT role_id FROM sys_role WHERE role_key = 'common')
   AND menu_id IN (100, 1000, 1001, 1002, 1003, 1004, 1005, 1006,
                   101, 1007, 1008, 1009, 1010, 1011,
                   102, 1012, 1013, 1014, 1015);


-- ============================================================================
-- 第 4 段 · 日志删除权限收回（对应 sql/log_perm_tighten.sql）
--
-- 后台「操作日志」页没有任何删除入口，但 DELETE /monitor/operlog/{ids} 接口仍在。
-- 审计日志的删除只应留给超管，普通角色保留查询 + 导出 + 账户解锁。
-- ============================================================================

SELECT '--- 4. 日志权限 ---' AS `section`;

DELETE rm
  FROM sys_role_menu rm
  JOIN sys_role r ON r.role_id = rm.role_id
  JOIN sys_menu m ON m.menu_id = rm.menu_id
 WHERE r.role_key = 'common'
   AND m.perms IN ('monitor:operlog:remove', 'monitor:logininfor:remove');


-- ============================================================================
-- 第 5 段 · 系统工具组收口（对应 sql/tool_perm_tighten.sql）
--
-- 「表单构建 / 代码生成 / 系统接口」三个页面 visible=1（侧栏隐藏），但接口仍在。
-- 普通角色持有 tool:gen:code（下载源码）/ tool:gen:import（导入任意库表）即可绕过隐藏。
-- 超管走 @ss.hasPermi 的 admin 短路，不受影响。
-- ============================================================================

SELECT '--- 5. 工具组权限 ---' AS `section`;

-- 5.1 收回普通角色全部 tool:* 权限
DELETE rm
  FROM sys_role_menu rm
  JOIN sys_role r ON r.role_id = rm.role_id
  JOIN sys_menu m ON m.menu_id = rm.menu_id
 WHERE r.role_key = 'common'
   AND m.perms LIKE 'tool:%';

-- 5.2 停用三个工具菜单 + 父目录「系统工具」（子菜单全停用后父目录会变成空节点）
UPDATE sys_menu SET status = 1, update_time = NOW()
 WHERE menu_id IN (3, 115, 116, 117) AND status = 0;


-- ============================================================================
-- 第 6 段 · 缓存清理权限拆分 + Druid 数据监控下线（对应 sql/monitor_cache_perm.sql）
--
-- 原实现只需 monitor:cache:list 就能清空整个 Redis（含他人会话、限流计数）。
-- 拆成 monitor:cache:remove（清分组/单键）与 monitor:cache:all（清全部），只授超管。
-- ============================================================================

SELECT '--- 6. 缓存与 Druid ---' AS `section`;

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache,
                      menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
SELECT 1061, '缓存清理', 114, 1, '#', '', 1, 0, 'F', '0', '0', 'monitor:cache:remove', '#', 'admin', NOW(), '', NULL, '清理缓存分组与单个键'
 WHERE NOT EXISTS (SELECT 1 FROM (SELECT menu_id FROM sys_menu) t WHERE t.menu_id = 1061)
   AND EXISTS (SELECT 1 FROM (SELECT menu_id FROM sys_menu) t2 WHERE t2.menu_id = 114);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache,
                      menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
SELECT 1062, '清空全部缓存', 114, 2, '#', '', 1, 0, 'F', '0', '0', 'monitor:cache:all', '#', 'admin', NOW(), '', NULL, '清空 Redis 全部键（保留操作者会话）'
 WHERE NOT EXISTS (SELECT 1 FROM (SELECT menu_id FROM sys_menu) t WHERE t.menu_id = 1062)
   AND EXISTS (SELECT 1 FROM (SELECT menu_id FROM sys_menu) t2 WHERE t2.menu_id = 114);

-- 只授超级管理员
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
  FROM sys_role r
  JOIN sys_menu m ON m.menu_id IN (1061, 1062)
 WHERE r.role_key = 'admin';

-- 下线 Druid「数据监控」：statViewServlet 已默认关闭，页面 iframe 打开就是 404
DELETE FROM sys_role_menu WHERE menu_id = 111;
DELETE FROM sys_menu WHERE menu_id = 111;


-- ============================================================================
-- 第 7 段 · 菜单对齐（系统通知 / 操作日志）
--
-- 注意：这一段依赖「系统组」父菜单 1152 已存在。生产若还是 RuoYi 原生菜单树，
-- 1152 不存在，下面的 UPDATE 会被 WHERE 条件挡掉，不会把 500 挂到空父级下。
-- ============================================================================

SELECT '--- 7. 菜单对齐 ---' AS `section`;

-- 7.1 107「通知公告」→「系统通知」，指向 system/notice/index（需前端为同一版本）
UPDATE sys_menu
   SET menu_name = '系统通知', component = 'system/notice/index', order_num = 1, update_time = NOW()
 WHERE menu_id = 107
   AND (menu_name <> '系统通知' OR IFNULL(component, '') <> 'system/notice/index' OR order_num <> 1);

-- 7.2 四个按钮文案「公告」→「通知」
UPDATE sys_menu SET menu_name = '通知查询', update_time = NOW() WHERE menu_id = 1035 AND menu_name <> '通知查询';
UPDATE sys_menu SET menu_name = '通知新增', update_time = NOW() WHERE menu_id = 1036 AND menu_name <> '通知新增';
UPDATE sys_menu SET menu_name = '通知修改', update_time = NOW() WHERE menu_id = 1037 AND menu_name <> '通知修改';
UPDATE sys_menu SET menu_name = '通知删除', update_time = NOW() WHERE menu_id = 1038 AND menu_name <> '通知删除';

-- 7.3 500 操作日志挂到系统组 1152（仅当 1152 存在）
UPDATE sys_menu
   SET parent_id = 1152, menu_name = '操作日志', component = 'system/operlog/index', order_num = 2, update_time = NOW()
 WHERE menu_id = 500
   AND EXISTS (SELECT 1 FROM (SELECT menu_id FROM sys_menu) t WHERE t.menu_id = 1152)
   AND (IFNULL(parent_id, 0) <> 1152 OR menu_name <> '操作日志' OR IFNULL(component, '') <> 'system/operlog/index');

-- 7.4 原本只绑了 500 的角色补上 1152，否则提到新父级后该角色看不到这个菜单
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT DISTINCT rm.role_id, 1152
  FROM sys_role_menu rm
 WHERE rm.menu_id = 500
   AND EXISTS (SELECT 1 FROM (SELECT menu_id FROM sys_menu) t WHERE t.menu_id = 1152);


-- ============================================================================
-- 第 8 段 · 数据清理
-- ============================================================================

SELECT '--- 8. 数据清理 ---' AS `section`;

-- 8.1 RuoYi 自带的 2018 示例公告（标题在库里就是乱码），与业务无关
DELETE FROM sys_notice WHERE notice_title LIKE '%2018-07-01%';

-- 8.2 通知演示数据。sql/noticeCenter_demo.sql 曾灌入 5 条，position 四个选项各铺一遍，
--     read_rate 是手写值。生产若没执行过该脚本，这段影响 0 行。
--     按「标题 + 创建人」双重条件删除，不按 notice_id 硬删，避免误伤生产真实通知。
SELECT '即将删除的演示通知（先看一眼，应为 5 条或 0 条）' AS `check`;
SELECT notice_id, notice_title, create_by, create_time
  FROM sys_notice
 WHERE create_by = 'admin'
   AND notice_title IN ('📌 V3.2 版本更新公告', '双十二会员限时 5 折', '系统维护通知',
                        '隐私政策更新说明', '春节客服值班安排');

DELETE FROM sys_notice
 WHERE create_by = 'admin'
   AND notice_title IN ('📌 V3.2 版本更新公告', '双十二会员限时 5 折', '系统维护通知',
                        '隐私政策更新说明', '春节客服值班安排');


-- ============================================================================
-- 第 9 段 · 字典重复项清理（**默认不执行，需人工确认后手动取消注释**）
--
-- 历史上有多个初始化脚本重复往 sys_dict_type / sys_dict_data 插数据，
-- 导致 App 版本页的状态下拉出现两套「未发布/已发布/已停用」（共 6 项）。
-- 下面先列出重复项；确认无误后，把 DELETE 段前的 `-- ` 去掉再单独执行一次。
-- 执行前请备份：mysqldump 你的库 sys_dict_type sys_dict_data > dict_backup.sql
-- ============================================================================

SELECT '--- 9. 字典重复项体检（只读） ---' AS `section`;

SELECT dict_type, dict_value, COUNT(*) AS cnt, GROUP_CONCAT(dict_code ORDER BY dict_code) AS codes
  FROM sys_dict_data
 GROUP BY dict_type, dict_value
HAVING COUNT(*) > 1;

SELECT '字典数据孤儿（类型已不存在）' AS `check`;
SELECT d.dict_code, d.dict_type, d.dict_label
  FROM sys_dict_data d
  LEFT JOIN sys_dict_type t ON t.dict_type = d.dict_type
 WHERE t.dict_id IS NULL;

SELECT '字典类型重复' AS `check`;
SELECT dict_type, COUNT(*) AS cnt, GROUP_CONCAT(dict_id ORDER BY dict_id) AS ids
  FROM sys_dict_type
 GROUP BY dict_type
HAVING COUNT(*) > 1;

-- ---------- 以下 DELETE 默认注释，确认后取消注释单独执行 ----------
-- DELETE d FROM sys_dict_data d
--   JOIN (SELECT dict_type, dict_value, MIN(dict_code) AS keep_code
--           FROM sys_dict_data GROUP BY dict_type, dict_value HAVING COUNT(*) > 1) k
--     ON k.dict_type = d.dict_type AND k.dict_value = d.dict_value
--  WHERE d.dict_code > k.keep_code;
--
-- DELETE d FROM sys_dict_data d
--   LEFT JOIN sys_dict_type t ON t.dict_type = d.dict_type
--  WHERE t.dict_id IS NULL;
--
-- DELETE t FROM sys_dict_type t
--   JOIN (SELECT dict_type, MIN(dict_id) AS keep_id
--           FROM sys_dict_type GROUP BY dict_type HAVING COUNT(*) > 1) k
--     ON k.dict_type = t.dict_type
--  WHERE t.dict_id > k.keep_id;


-- ============================================================================
-- 第 10 段 · 执行后校验
-- 逐条对照，全部符合才算这条脚本跑对了。
-- ============================================================================

SELECT '--- 10.1 sys_notice 列（应为 9 原生 + 8 扩展 = 17 列左右） ---' AS `section`;
SELECT column_name, column_type, is_nullable, column_default
  FROM information_schema.columns
 WHERE table_schema = DATABASE() AND table_name = 'sys_notice'
 ORDER BY ordinal_position;

SELECT '--- 10.2 权限点是否就位 ---' AS `section`;
SELECT menu_id, menu_name, parent_id, perms, status
  FROM sys_menu
 WHERE menu_id IN (1153, 1180, 1181, 1182, 1061, 1062)
 ORDER BY menu_id;

SELECT '--- 10.3 普通角色剩余的危险权限（应全为 0 行） ---' AS `section`;
SELECT r.role_key, m.menu_id, m.menu_name, m.perms
  FROM sys_role r
  JOIN sys_role_menu rm ON rm.role_id = r.role_id
  JOIN sys_menu m ON m.menu_id = rm.menu_id
 WHERE r.role_key = 'common'
   AND (m.perms LIKE 'tool:%'
        OR m.perms IN ('monitor:operlog:remove', 'monitor:logininfor:remove',
                       'monitor:cache:all')
        OR m.menu_id IN (100, 101, 102));

SELECT '--- 10.4 普通角色剩余菜单数（测试服收口后为 98，收口前 130+；明显偏大说明第 3.4 段没生效） ---' AS `section`;
SELECT r.role_key, COUNT(*) AS `menu_count`
  FROM sys_role r
  JOIN sys_role_menu rm ON rm.role_id = r.role_id
 WHERE r.role_key = 'common'
 GROUP BY r.role_key;

SELECT '--- 10.5 工具组是否已停用（status 应为 1） ---' AS `section`;
SELECT menu_id, menu_name, visible, status FROM sys_menu WHERE menu_id IN (3, 115, 116, 117) ORDER BY menu_id;

SELECT '--- 10.6 Druid 菜单是否已删除（应 0 行） ---' AS `section`;
SELECT menu_id, menu_name FROM sys_menu WHERE menu_id = 111;

SELECT '--- 10.7 容量历史表 ---' AS `section`;
SELECT COUNT(*) AS `rows`, MIN(record_date) AS `first`, MAX(record_date) AS `last` FROM qiniu_capacity_history;

SELECT '--- 10.8 演示通知是否清干净（应只剩真实通知） ---' AS `section`;
SELECT COUNT(*) AS `notice_total` FROM sys_notice;

SELECT '=== 脚本执行完毕。请重新登录后台，并核对 10.x 各段输出。 ===' AS `done`;
