-- V3: ER diagram v1.4 (openapi 2.5.0). Applies on top of V1 + V2, which are never edited.
-- Identical copy lives in db/migration/test. Always change both folders together.
--
-- Needs PostgreSQL 13+ (gen_random_uuid() is built in; no pgcrypto extension required).
-- Flyway runs this file in one transaction: if any statement fails, nothing is applied.

DO $$
BEGIN
    IF current_setting('server_version_num')::int < 130000 THEN
        RAISE EXCEPTION 'V3 needs PostgreSQL 13 or newer (gen_random_uuid() built in), found %',
            current_setting('server_version');
END IF;
END $$;

-- ---------------------------------------------------------------- USERS
-- 5 consecutive failed logins set status LOCKED (logic comes in a later stage). Reset to 0 on success / reset.
ALTER TABLE users ADD COLUMN failed_login_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE users
    ADD CONSTRAINT ck_users_failed_login_attempts CHECK (failed_login_attempts >= 0);

-- ---------------------------------------------------------------- ONE ADMIN PER WORKSPACE
-- Clean up legacy data first, otherwise the unique index below cannot be built.
-- Keeps ONE admin per workspace: the creator if he is an ADMIN, else the earliest member (lowest id).
-- Every other ADMIN becomes EDITOR. This only ever REMOVES privilege, it never grants any.
DO $$
DECLARE
demoted  INTEGER;
    no_admin INTEGER;
BEGIN
WITH ranked AS (
    SELECT m.id,
           ROW_NUMBER() OVER (
                   PARTITION BY m.workspace_id
                   ORDER BY (m.user_id = w.created_by_user_id) DESC, m.joined_at, m.id) AS rn
    FROM workspace_members m
             JOIN workspaces w ON w.id = m.workspace_id
    WHERE m.role = 'ADMIN'
)
UPDATE workspace_members m SET role = 'EDITOR'
    FROM ranked r WHERE r.id = m.id AND r.rn > 1;
GET DIAGNOSTICS demoted = ROW_COUNT;

SELECT COUNT(*) INTO no_admin FROM workspaces w
WHERE NOT EXISTS (SELECT 1 FROM workspace_members m WHERE m.workspace_id = w.id AND m.role = 'ADMIN');

RAISE NOTICE 'V3: % extra ADMIN membership(s) demoted to EDITOR; % workspace(s) currently have no ADMIN (left untouched, nobody is promoted automatically)',
        demoted, no_admin;
END $$;

CREATE UNIQUE INDEX uq_workspace_one_admin ON workspace_members (workspace_id) WHERE role = 'ADMIN';

-- ---------------------------------------------------------------- UUID IDS (dashboards, widget_configs)
-- Every row gets a FRESH random UUID (gen_random_uuid()). The old BIGINT id is never turned into, or mapped to,
-- the UUID, so old sequential ids reveal nothing about the new public ids. The child column
-- widget_configs.dashboard_id is re-pointed through the old id inside this transaction only; no mapping
-- table is kept. Old BIGINT ids stop working in URLs after this migration (expected, pre-release).

ALTER TABLE dashboards ADD COLUMN id_new UUID NOT NULL DEFAULT gen_random_uuid();   -- volatile default: one value per row
ALTER TABLE widget_configs ADD COLUMN id_new UUID NOT NULL DEFAULT gen_random_uuid();
ALTER TABLE widget_configs ADD COLUMN dashboard_id_new UUID;

UPDATE widget_configs w
SET dashboard_id_new = d.id_new
    FROM dashboards d
WHERE d.id = w.dashboard_id AND d.workspace_id = w.workspace_id;

ALTER TABLE widget_configs ALTER COLUMN dashboard_id_new SET NOT NULL;   -- fails loudly if a widget had no dashboard

ALTER TABLE widget_configs DROP CONSTRAINT fk_widget_configs_dashboard;
DROP INDEX idx_widget_configs_dashboard;
ALTER TABLE widget_configs DROP COLUMN dashboard_id;
ALTER TABLE widget_configs DROP COLUMN id;            -- drops the BIGINT primary key with it
ALTER TABLE widget_configs RENAME COLUMN id_new TO id;
ALTER TABLE widget_configs RENAME COLUMN dashboard_id_new TO dashboard_id;
ALTER TABLE widget_configs ADD CONSTRAINT widget_configs_pkey PRIMARY KEY (id);

ALTER TABLE dashboards DROP COLUMN id;                -- drops the primary key and uq_dashboards_workspace_id with it
ALTER TABLE dashboards RENAME COLUMN id_new TO id;
ALTER TABLE dashboards ADD CONSTRAINT dashboards_pkey PRIMARY KEY (id);
ALTER TABLE dashboards ADD CONSTRAINT uq_dashboards_workspace_id UNIQUE (workspace_id, id);

ALTER TABLE widget_configs
    ADD CONSTRAINT fk_widget_configs_dashboard
        FOREIGN KEY (workspace_id, dashboard_id) REFERENCES dashboards (workspace_id, id) ON DELETE CASCADE;
CREATE INDEX idx_widget_configs_dashboard ON widget_configs (dashboard_id);

-- ---------------------------------------------------------------- WIDGET_CONFIGS.date_bucket
ALTER TABLE widget_configs ADD COLUMN date_bucket VARCHAR(10);
ALTER TABLE widget_configs
    ADD CONSTRAINT ck_widget_configs_date_bucket CHECK (date_bucket IS NULL OR date_bucket IN ('DAY', 'MONTH'));

-- ---------------------------------------------------------------- SOFT DELETE (workspaces, dashboards, widget_configs)
-- is_deleted + deleted_at always move together. The ADMIN restores or confirms within 10 hours, then the purge job
-- removes the row for good (ON DELETE CASCADE does the rest). The partial indexes keep the purge scan small.
ALTER TABLE workspaces ADD COLUMN is_deleted BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE workspaces ADD COLUMN deleted_at TIMESTAMPTZ;
ALTER TABLE workspaces ADD CONSTRAINT ck_workspaces_soft_delete
    CHECK ((is_deleted AND deleted_at IS NOT NULL) OR (NOT is_deleted AND deleted_at IS NULL));
CREATE INDEX idx_workspaces_deleted_at ON workspaces (deleted_at) WHERE is_deleted;

ALTER TABLE dashboards ADD COLUMN is_deleted BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE dashboards ADD COLUMN deleted_at TIMESTAMPTZ;
ALTER TABLE dashboards ADD CONSTRAINT ck_dashboards_soft_delete
    CHECK ((is_deleted AND deleted_at IS NOT NULL) OR (NOT is_deleted AND deleted_at IS NULL));
CREATE INDEX idx_dashboards_deleted_at ON dashboards (deleted_at) WHERE is_deleted;

ALTER TABLE widget_configs ADD COLUMN is_deleted BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE widget_configs ADD COLUMN deleted_at TIMESTAMPTZ;
ALTER TABLE widget_configs ADD CONSTRAINT ck_widget_configs_soft_delete
    CHECK ((is_deleted AND deleted_at IS NOT NULL) OR (NOT is_deleted AND deleted_at IS NULL));
CREATE INDEX idx_widget_configs_deleted_at ON widget_configs (deleted_at) WHERE is_deleted;

-- ---------------------------------------------------------------- TIMESTAMP -> TIMESTAMPTZ
-- Old values are treated as UTC (decision recorded in ER v1.4). If a JVM that wrote old rows ran in another
-- time zone, those rows are shifted by that offset; fine for pre-release data.
ALTER TABLE users             ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC';
ALTER TABLE workspaces        ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC';
ALTER TABLE workspace_members ALTER COLUMN joined_at  TYPE TIMESTAMPTZ USING joined_at  AT TIME ZONE 'UTC';
ALTER TABLE datasets          ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC';
ALTER TABLE dashboards        ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC';
ALTER TABLE dashboards        ALTER COLUMN updated_at TYPE TIMESTAMPTZ USING updated_at AT TIME ZONE 'UTC';
ALTER TABLE widget_configs    ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC';
ALTER TABLE widget_configs    ALTER COLUMN updated_at TYPE TIMESTAMPTZ USING updated_at AT TIME ZONE 'UTC';
ALTER TABLE refresh_tokens    ALTER COLUMN expires_at TYPE TIMESTAMPTZ USING expires_at AT TIME ZONE 'UTC';
ALTER TABLE refresh_tokens    ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC';

-- ---------------------------------------------------------------- PASSWORD_RESET_TOKENS (R12)
-- Single-use link, valid 15 minutes from created_at (checked by the service), row deleted when used.
-- Only the SHA-256 hash is stored. The CHECK accepts only 64 lowercase hex characters, the exact shape of
-- HexFormat.of().formatHex(sha256), so a typical raw token (base64/URL-safe, other length) is rejected by the
-- database. It cannot prove a 64-hex string is a hash; hashing itself is done in the service.
CREATE TABLE password_reset_tokens
(
    id         BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_password_reset_tokens_hash UNIQUE (token_hash),
    CONSTRAINT ck_password_reset_tokens_hash CHECK (token_hash ~ '^[0-9a-f]{64}$')
    );
CREATE INDEX idx_password_reset_tokens_user ON password_reset_tokens (user_id);
CREATE INDEX idx_password_reset_tokens_created_at ON password_reset_tokens (created_at);

-- ---------------------------------------------------------------- AUDIT_LOGS (R13)
-- workspace_id FK is ON DELETE SET NULL so history survives a permanent workspace delete.
-- user_id deliberately has NO foreign key (history must survive user changes). entity_id is text (BIGINT or UUID).
CREATE TABLE audit_logs
(
    id           BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    user_id      BIGINT,
    workspace_id BIGINT REFERENCES workspaces (id) ON DELETE SET NULL,
    action       VARCHAR(30) NOT NULL,
    entity_type  VARCHAR(50) NOT NULL,
    entity_id    VARCHAR(36) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_audit_logs_workspace_created ON audit_logs (workspace_id, created_at DESC);
CREATE INDEX idx_audit_logs_user ON audit_logs (user_id);
CREATE INDEX idx_audit_logs_created_at ON audit_logs (created_at DESC);