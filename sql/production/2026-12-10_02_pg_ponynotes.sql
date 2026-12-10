-- ============================================================================
-- 生产库变更脚本 · PostgreSQL（AppFlowy 业务库，库名通常为 ponynotes）
-- 版本：2026-12-10 ／ 对应代码提交 97e1b6e7（第 25 个模块）
--
-- 为什么单独一个文件：后台 MySQL 与业务 PG 是两个引擎，mysql 客户端无法执行 PG 语法，
-- 混在一个文件里没人能一次跑通。两个文件都必须执行，顺序随意（互不依赖）。
--
-- 适用范围：补齐后台「资金 / 内容 / 订阅补充包 / 微信 App 支付」四块依赖的 PG 表。
-- 这些表在本仓库里只有读，没有写（写入方在 App 端与支付回调），所以缺表的直接后果是
-- 对应后台页面 500，且 App 侧支付成功无法落库。
--
-- 设计原则：
--   * 全部幂等：CREATE TABLE / INDEX / ADD COLUMN 都带 IF NOT EXISTS，
--     种子数据用 ON CONFLICT DO NOTHING，重复执行不报错、不覆盖。
--   * 只新增独立表，不改 af_collab / af_user / af_published_collab 等 AppFlowy 主表结构
--     —— 那些表由 appflowy-cloud 服务自己迁移，动它会引发版本冲突。
--
-- 执行方式（在数据库主机上）：
--     psql -U postgres -d ponynotes -v ON_ERROR_STOP=1 -f 2026-12-10_02_pg_ponynotes.sql \
--       | tee prod_pg_$(date +%F).log
-- 建议加 -v ON_ERROR_STOP=1：任何一步失败立即停下，而不是带着半截状态继续跑。
--
-- 执行前务必备份（至少这四张表，若存在的话）：
--     pg_dump -U postgres -d ponynotes -t af_recharge_order -t af_wallet_flow \
--       -t af_publish_audit -t af_subscription_addons -t wechat_app_fulfillment \
--       > prod_pg_backup_$(date +%F).sql
--   表不存在时 pg_dump 会报警告，无妨。
-- ============================================================================


-- ============================================================================
-- 第 0 段 · 体检（只读）
-- ============================================================================

\echo '--- 0.1 版本与库 ---'
SELECT version() AS pg_version, current_database() AS db, current_schema() AS schema;

\echo '--- 0.2 本脚本涉及的 5 张表当前是否存在 ---'
SELECT t.name AS table_name,
       CASE WHEN c.relname IS NULL THEN '缺失（本次会创建）' ELSE '已存在' END AS state,
       COALESCE(c.reltuples::bigint, 0) AS approx_rows
  FROM (VALUES ('af_recharge_order'), ('af_wallet_flow'), ('af_publish_audit'),
               ('af_subscription_addons'), ('wechat_app_fulfillment')) AS t(name)
  LEFT JOIN pg_class c ON c.relname = t.name AND c.relkind = 'r'
  LEFT JOIN pg_namespace n ON n.oid = c.relnamespace AND n.nspname = current_schema();


-- ============================================================================
-- 第 1 段 · 充值订单与资金流水（对应 sql/financeTables.sql）
--
-- 后台「充值列表 / 资金流水」两页直读这两张表。表不存在 → 页面 500。
-- 注意：这两张表当前全仓库没有任何写入方，接入支付回调之前会一直是空表，
-- 页面显示空态是正确行为，不是 bug（文档第 31 章）。
-- ============================================================================

\echo '--- 1. af_recharge_order / af_wallet_flow ---'

CREATE TABLE IF NOT EXISTS af_recharge_order (
    id            bigserial PRIMARY KEY,
    recharge_no   varchar(40)    NOT NULL,
    uid           bigint,
    amount_yuan   numeric(10,2)  NOT NULL DEFAULT 0,
    channel       varchar(20)    NOT NULL DEFAULT 'wechat',
    status        varchar(20)    NOT NULL DEFAULT 'pending',
    created_at    timestamptz    NOT NULL DEFAULT now(),
    paid_at       timestamptz,
    refunded_at   timestamptz,
    remark        varchar(255)
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_af_recharge_order_no      ON af_recharge_order (recharge_no);
CREATE INDEX        IF NOT EXISTS idx_af_recharge_order_created ON af_recharge_order (created_at DESC);
CREATE INDEX        IF NOT EXISTS idx_af_recharge_order_uid     ON af_recharge_order (uid);

COMMENT ON TABLE  af_recharge_order IS '充值订单（钱包充值）';
COMMENT ON COLUMN af_recharge_order.channel IS 'wechat/alipay/douyin/apple';
COMMENT ON COLUMN af_recharge_order.status  IS 'pending 待支付 / paid 已到账 / refunded 已退款 / closed 已关闭';

CREATE TABLE IF NOT EXISTS af_wallet_flow (
    id            bigserial PRIMARY KEY,
    uid           bigint,
    flow_type     varchar(20)    NOT NULL,
    amount_yuan   numeric(10,2)  NOT NULL DEFAULT 0,
    balance_after numeric(10,2),
    ref_no        varchar(64),
    remark        varchar(255),
    created_at    timestamptz    NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_af_wallet_flow_created ON af_wallet_flow (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_af_wallet_flow_uid     ON af_wallet_flow (uid);

COMMENT ON TABLE  af_wallet_flow IS '资金流水（余额变动明细）';
COMMENT ON COLUMN af_wallet_flow.flow_type   IS 'recharge 充值 / consume 消费 / refund 退款 / membership 开通会员 / gift 赠送';
COMMENT ON COLUMN af_wallet_flow.amount_yuan IS '正数为收入，负数为支出';


-- ============================================================================
-- 第 2 段 · 发布内容审核表（对应 sql/af_publish_audit.sql）
--
-- 后台「已发布内容」页要读审核结论；表不存在 → 页面 500。
-- 只新增独立表，不动 af_published_collab（该表由 appflowy-cloud 维护）。
-- ============================================================================

\echo '--- 2. af_publish_audit ---'

-- gen_random_uuid() 在 PG13+ 内置；低版本需要 pgcrypto。失败不中断脚本。
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_proc WHERE proname = 'gen_random_uuid') THEN
        CREATE EXTENSION IF NOT EXISTS pgcrypto;
    END IF;
EXCEPTION WHEN OTHERS THEN
    RAISE NOTICE '无法自动创建 pgcrypto 扩展：%。若后续建表报 gen_random_uuid 不存在，请让 DBA 执行 CREATE EXTENSION pgcrypto;', SQLERRM;
END $$;

CREATE TABLE IF NOT EXISTS af_publish_audit (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id    uuid         NOT NULL,
    view_id         uuid         NOT NULL,
    publish_name    text,
    published_by    bigint,
    audit_status    varchar(20)  NOT NULL DEFAULT 'pending',
    risk_level      varchar(20)           DEFAULT 'none',
    label           varchar(128),
    reason          text,
    content_excerpt text,
    action          varchar(20)           DEFAULT 'none',
    provider        varchar(32),
    raw_response    jsonb,
    audited_at      timestamptz,
    operator        varchar(64),
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS af_publish_audit_uk             ON af_publish_audit (workspace_id, view_id);
CREATE INDEX        IF NOT EXISTS af_publish_audit_status_idx     ON af_publish_audit (audit_status);
CREATE INDEX        IF NOT EXISTS af_publish_audit_publisher_idx  ON af_publish_audit (published_by);

COMMENT ON TABLE  af_publish_audit IS '发布笔记内容审核记录';
COMMENT ON COLUMN af_publish_audit.audit_status IS 'pending 待审核 / pass 通过 / review 待人工复核 / reject 违规';
COMMENT ON COLUMN af_publish_audit.risk_level   IS 'none/low/medium/high';
COMMENT ON COLUMN af_publish_audit.action       IS 'none 未处理 / offline 已下架 / marked 已标记待复核';
COMMENT ON COLUMN af_publish_audit.content_excerpt IS '参与审核的文本摘要（截断）';


-- ============================================================================
-- 第 3 段 · 订阅补充包（对应 sql/af_subscription_addons.sql）
--
-- 后台「订阅补充包」页读这张表；App 端购买补充包也依赖它。
-- 6 条种子是真实商品配置（价格按现有定价），不是演示数据，生产需要。
-- 用 ON CONFLICT DO NOTHING：生产若已改过价格，不会被覆盖。
-- ============================================================================

\echo '--- 3. af_subscription_addons ---'

CREATE TABLE IF NOT EXISTS af_subscription_addons (
    id             serial PRIMARY KEY,
    addon_code     varchar(50)   NOT NULL UNIQUE,
    addon_name     varchar(100)  NOT NULL,
    addon_name_cn  varchar(100)  NOT NULL,
    addon_type     varchar(20)   NOT NULL,
    price_yuan     decimal(10,2) NOT NULL,
    storage_gb     integer,
    ai_chat_count  integer,
    ai_image_count integer,
    is_active      boolean       NOT NULL DEFAULT true,
    created_at     timestamptz   DEFAULT CURRENT_TIMESTAMP,
    updated_at     timestamptz   DEFAULT CURRENT_TIMESTAMP
);

-- 表若已存在但缺列（早期版本只有一部分字段），逐列补齐
ALTER TABLE af_subscription_addons ADD COLUMN IF NOT EXISTS addon_name_cn  varchar(100);
ALTER TABLE af_subscription_addons ADD COLUMN IF NOT EXISTS storage_gb     integer;
ALTER TABLE af_subscription_addons ADD COLUMN IF NOT EXISTS ai_chat_count  integer;
ALTER TABLE af_subscription_addons ADD COLUMN IF NOT EXISTS ai_image_count integer;
ALTER TABLE af_subscription_addons ADD COLUMN IF NOT EXISTS is_active      boolean NOT NULL DEFAULT true;

CREATE UNIQUE INDEX IF NOT EXISTS uk_addon_code ON af_subscription_addons (addon_code);
CREATE INDEX        IF NOT EXISTS idx_addon_type ON af_subscription_addons (addon_type);

COMMENT ON TABLE  af_subscription_addons IS '订阅补充包表';
COMMENT ON COLUMN af_subscription_addons.addon_type      IS 'storage 存储包 / ai_token AI 次数包';
COMMENT ON COLUMN af_subscription_addons.storage_gb      IS '存储空间（GB，仅 addon_type=storage 有效）';
COMMENT ON COLUMN af_subscription_addons.ai_chat_count   IS 'AI 对话次数（仅 addon_type=ai_token 有效）';
COMMENT ON COLUMN af_subscription_addons.ai_image_count  IS 'AI 图片生成次数（仅 addon_type=ai_token 有效）';

INSERT INTO af_subscription_addons
    (addon_code, addon_name, addon_name_cn, addon_type, price_yuan, storage_gb, ai_chat_count, ai_image_count, is_active)
VALUES
    ('storage_5gb',    '5GB Storage',    '5GB存储包',      'storage',   9.90,   5, NULL, NULL, true),
    ('storage_20gb',   '20GB Storage',   '20GB存储包',     'storage',  29.90,  20, NULL, NULL, true),
    ('storage_50gb',   '50GB Storage',   '50GB存储包',     'storage',  69.90,  50, NULL, NULL, true),
    ('ai_token_100',   '100 AI Tokens',  '100次AI对话包',  'ai_token', 19.90, NULL, 100,   20, true),
    ('ai_token_400',   '400 AI Tokens',  '400次AI对话包',  'ai_token', 59.90, NULL, 400,   80, true),
    ('ai_token_1000',  '1000 AI Tokens', '1000次AI对话包', 'ai_token',149.90, NULL,1000,  200, true)
ON CONFLICT (addon_code) DO NOTHING;


-- ============================================================================
-- 第 4 段 · 微信 App 支付履约记录（对应 sql/wechat_app_payment.sql）
--
-- WechatAppSubscriptionService 用它做「同一订单只续期一次」的幂等键。
-- 表不存在时微信 App 支付回调会失败（续不了会员）。
-- ============================================================================

\echo '--- 4. wechat_app_fulfillment ---'

CREATE TABLE IF NOT EXISTS wechat_app_fulfillment (
    order_no        varchar(32) PRIMARY KEY,
    subscription_id bigint,
    created_at      timestamptz NOT NULL DEFAULT now()
);

COMMENT ON TABLE wechat_app_fulfillment IS '微信 App 支付履约去重表（同一订单只续期一次）';


-- ============================================================================
-- 第 5 段 · 执行后校验
-- ============================================================================

\echo '--- 5.1 五张表是否都在 ---'
SELECT t.name AS table_name,
       CASE WHEN c.relname IS NULL THEN '缺失 ✗' ELSE '存在 ✓' END AS state
  FROM (VALUES ('af_recharge_order'), ('af_wallet_flow'), ('af_publish_audit'),
               ('af_subscription_addons'), ('wechat_app_fulfillment')) AS t(name)
  LEFT JOIN pg_class c ON c.relname = t.name AND c.relkind = 'r';

\echo '--- 5.2 补充包应有 6 条（价格被生产改过也算正常） ---'
SELECT addon_code, addon_name_cn, addon_type, price_yuan, is_active
  FROM af_subscription_addons
 ORDER BY addon_type, price_yuan;

\echo '--- 5.3 索引是否就位 ---'
SELECT tablename, indexname
  FROM pg_indexes
 WHERE tablename IN ('af_recharge_order','af_wallet_flow','af_publish_audit',
                     'af_subscription_addons','wechat_app_fulfillment')
 ORDER BY tablename, indexname;

\echo '--- 5.4 充值/流水行数（0 行属正常，没接支付回调就没有数据） ---'
SELECT 'af_recharge_order' AS table_name, COUNT(*) AS rows FROM af_recharge_order
UNION ALL
SELECT 'af_wallet_flow', COUNT(*) FROM af_wallet_flow;

\echo '=== PG 脚本执行完毕 ==='
