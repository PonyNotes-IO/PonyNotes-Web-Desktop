-- 资金模块空表（测试库 PG，2026-12-08）
-- 目的：充值列表 / 资金流水两页有明确的表可读，App 端与支付回调接入后数据自动出现。
-- 当前 0 行，页面显示空态，不做任何造假。

create table if not exists af_recharge_order (
    id            bigserial primary key,
    recharge_no   varchar(40)    not null,
    uid           bigint,
    amount_yuan   numeric(10, 2) not null default 0,
    channel       varchar(20)    not null default 'wechat',
    status        varchar(20)    not null default 'pending',
    created_at    timestamptz    not null default now(),
    paid_at       timestamptz,
    refunded_at   timestamptz,
    remark        varchar(255)
);

create unique index if not exists uk_af_recharge_order_no on af_recharge_order (recharge_no);
create index if not exists idx_af_recharge_order_created on af_recharge_order (created_at desc);
create index if not exists idx_af_recharge_order_uid on af_recharge_order (uid);

comment on table  af_recharge_order is '充值订单（钱包充值）';
comment on column af_recharge_order.channel is 'wechat/alipay/douyin/apple';
comment on column af_recharge_order.status  is 'pending 待支付 / paid 已到账 / refunded 已退款 / closed 已关闭';

create table if not exists af_wallet_flow (
    id            bigserial primary key,
    uid           bigint,
    flow_type     varchar(20)    not null,
    amount_yuan   numeric(10, 2) not null default 0,
    balance_after numeric(10, 2),
    ref_no        varchar(64),
    remark        varchar(255),
    created_at    timestamptz    not null default now()
);

create index if not exists idx_af_wallet_flow_created on af_wallet_flow (created_at desc);
create index if not exists idx_af_wallet_flow_uid on af_wallet_flow (uid);

comment on table  af_wallet_flow is '资金流水（余额变动明细）';
comment on column af_wallet_flow.flow_type   is 'recharge 充值 / consume 消费 / refund 退款 / membership 开通会员 / gift 赠送';
comment on column af_wallet_flow.amount_yuan is '正数为收入，负数为支出';
