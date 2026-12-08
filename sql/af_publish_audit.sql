-- 发布笔记内容审核记录表
-- 目标库：PostgreSQL（ponynotes）
-- 说明：af_published_collab 由 appflowy-cloud 服务维护，此处仅新增独立审核表，不改动原表结构。

CREATE TABLE IF NOT EXISTS af_publish_audit
(
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id    uuid        NOT NULL,
    view_id         uuid        NOT NULL,
    publish_name    text,
    published_by    bigint,
    audit_status    varchar(20) NOT NULL DEFAULT 'pending',
    risk_level      varchar(20)          DEFAULT 'none',
    label           varchar(128),
    reason          text,
    content_excerpt text,
    action          varchar(20)          DEFAULT 'none',
    provider        varchar(32),
    raw_response    jsonb,
    audited_at      timestamptz,
    operator        varchar(64),
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now()
);

-- audit_status: pending 待审核 / pass 通过 / review 待人工复核 / reject 违规
-- risk_level  : none / low / medium / high
-- action      : none 未处理 / offline 已下架 / marked 已标记待复核

CREATE UNIQUE INDEX IF NOT EXISTS af_publish_audit_uk
    ON af_publish_audit (workspace_id, view_id);

CREATE INDEX IF NOT EXISTS af_publish_audit_status_idx
    ON af_publish_audit (audit_status);

CREATE INDEX IF NOT EXISTS af_publish_audit_publisher_idx
    ON af_publish_audit (published_by);

COMMENT ON TABLE af_publish_audit IS '发布笔记内容审核记录';
COMMENT ON COLUMN af_publish_audit.audit_status IS 'pending 待审核 / pass 通过 / review 待人工复核 / reject 违规';
COMMENT ON COLUMN af_publish_audit.risk_level IS 'none/low/medium/high';
COMMENT ON COLUMN af_publish_audit.action IS 'none 未处理 / offline 已下架 / marked 已标记待复核';
COMMENT ON COLUMN af_publish_audit.content_excerpt IS '参与审核的文本摘要（截断）';
