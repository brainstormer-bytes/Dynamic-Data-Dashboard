-- Stage 1 schema checks. Run after V3 (and optionally the sample data) on a scratch/test database:
--   psql -v ON_ERROR_STOP=1 -d <db> -f verify_v3.sql
-- Everything runs inside a transaction that is rolled back at the end. Each expect_fail() must hit the named
-- constraint; if a statement succeeds when it should not, the script aborts with an error.
BEGIN;

CREATE FUNCTION pg_temp.expect_fail(stmt TEXT, expected TEXT) RETURNS void AS $$
BEGIN
EXECUTE stmt;
RAISE EXCEPTION 'EXPECTED FAILURE DID NOT HAPPEN (%): %', expected, stmt;
EXCEPTION WHEN SQLSTATE '23505' OR SQLSTATE '23514' OR SQLSTATE '23502' OR SQLSTATE '23503' THEN
    IF SQLERRM NOT LIKE '%' || expected || '%' THEN
        RAISE EXCEPTION 'Wrong constraint: wanted %, got: %', expected, SQLERRM;
END IF;
    RAISE NOTICE 'ok  % rejected', expected;
END $$ LANGUAGE plpgsql;

INSERT INTO users (email, display_name, password) VALUES ('verify.a@x.test', 'A', 'x'), ('verify.b@x.test', 'B', 'x');
INSERT INTO workspaces (created_by_user_id, name)
SELECT id, 'verify-ws' FROM users WHERE email = 'verify.a@x.test';

INSERT INTO workspace_members (workspace_id, user_id, role)
SELECT w.id, u.id, 'ADMIN' FROM workspaces w, users u WHERE w.name = 'verify-ws' AND u.email = 'verify.a@x.test';

-- one ADMIN per workspace
SELECT pg_temp.expect_fail(
               $q$INSERT INTO workspace_members (workspace_id, user_id, role)
     SELECT w.id, u.id, 'ADMIN' FROM workspaces w, users u WHERE w.name='verify-ws' AND u.email='verify.b@x.test'$q$,
               'uq_workspace_one_admin');
-- a second member with another role is fine
INSERT INTO workspace_members (workspace_id, user_id, role)
SELECT w.id, u.id, 'EDITOR' FROM workspaces w, users u WHERE w.name = 'verify-ws' AND u.email = 'verify.b@x.test';
-- promoting the EDITOR without demoting the ADMIN must fail (no privilege escalation by a plain UPDATE)
SELECT pg_temp.expect_fail(
               $q$UPDATE workspace_members SET role='ADMIN' WHERE role='EDITOR' AND workspace_id=(SELECT id FROM workspaces WHERE name='verify-ws')$q$,
               'uq_workspace_one_admin');

-- soft-delete flag and timestamp must move together
SELECT pg_temp.expect_fail($q$UPDATE workspaces SET is_deleted = TRUE WHERE name='verify-ws'$q$, 'ck_workspaces_soft_delete');
SELECT pg_temp.expect_fail($q$UPDATE workspaces SET deleted_at = now() WHERE name='verify-ws'$q$, 'ck_workspaces_soft_delete');

-- password reset tokens: only 64 lowercase hex (SHA-256 shape)
SELECT pg_temp.expect_fail(
               $q$INSERT INTO password_reset_tokens (user_id, token_hash) SELECT id, 'raw-token-abc' FROM users WHERE email='verify.a@x.test'$q$,
               'ck_password_reset_tokens_hash');
SELECT pg_temp.expect_fail(
               $q$INSERT INTO password_reset_tokens (user_id, token_hash) SELECT id, upper(repeat('ab',32)) FROM users WHERE email='verify.a@x.test'$q$,
               'ck_password_reset_tokens_hash');
INSERT INTO password_reset_tokens (user_id, token_hash)
SELECT id, encode(sha256('some-raw-token'::bytea), 'hex') FROM users WHERE email = 'verify.a@x.test';
SELECT pg_temp.expect_fail(
               $q$INSERT INTO password_reset_tokens (user_id, token_hash) SELECT id, encode(sha256('some-raw-token'::bytea), 'hex') FROM users WHERE email='verify.b@x.test'$q$,
               'uq_password_reset_tokens_hash');

-- widget / dashboard rules
INSERT INTO datasets (workspace_id, dataset_key, name) SELECT id, 'verify', 'V' FROM workspaces WHERE name='verify-ws';
INSERT INTO dashboards (workspace_id, created_by_user_id, name)
SELECT w.id, u.id, 'verify-dash' FROM workspaces w, users u WHERE w.name='verify-ws' AND u.email='verify.a@x.test';
SELECT pg_temp.expect_fail(
               $q$INSERT INTO widget_configs (dashboard_id, workspace_id, dataset_id, widget_name, chart_type, metric_column_key, aggregation, date_bucket)
     SELECT d.id, d.workspace_id, ds.id, 'w', 'LINE', 'amount', 'SUM', 'YEAR' FROM dashboards d, datasets ds WHERE d.name='verify-dash' AND ds.dataset_key='verify'$q$,
               'ck_widget_configs_date_bucket');
-- a widget cannot point at a dashboard of another workspace (composite FK = tenant isolation)
INSERT INTO workspaces (created_by_user_id, name) SELECT id, 'verify-ws2' FROM users WHERE email='verify.a@x.test';
SELECT pg_temp.expect_fail(
               $q$INSERT INTO widget_configs (dashboard_id, workspace_id, dataset_id, widget_name, chart_type, metric_column_key, aggregation)
     SELECT d.id, (SELECT id FROM workspaces WHERE name='verify-ws2'), ds.id, 'w', 'KPI', 'amount', 'SUM'
            FROM dashboards d, datasets ds WHERE d.name='verify-dash' AND ds.dataset_key='verify'$q$,
               'fk_widget_configs');
INSERT INTO widget_configs (dashboard_id, workspace_id, dataset_id, widget_name, chart_type, metric_column_key, aggregation, date_bucket)
SELECT d.id, d.workspace_id, ds.id, 'w-ok', 'LINE', 'saleDate', 'COUNT', 'MONTH' FROM dashboards d, datasets ds WHERE d.name='verify-dash' AND ds.dataset_key='verify';

-- ids really are UUIDs, random, not derived from a number
DO $$
DECLARE t TEXT;
BEGIN
SELECT data_type INTO t FROM information_schema.columns WHERE table_name='dashboards' AND column_name='id';
IF t <> 'uuid' THEN RAISE EXCEPTION 'dashboards.id is %', t; END IF;
SELECT data_type INTO t FROM information_schema.columns WHERE table_name='widget_configs' AND column_name='id';
IF t <> 'uuid' THEN RAISE EXCEPTION 'widget_configs.id is %', t; END IF;
    RAISE NOTICE 'ok  dashboards.id and widget_configs.id are uuid';
END $$;

-- audit history survives a permanent workspace delete (FK SET NULL), user_id has no FK
INSERT INTO audit_logs (user_id, workspace_id, action, entity_type, entity_id)
SELECT 999999, id, 'DELETE', 'WORKSPACE', id::text FROM workspaces WHERE name='verify-ws2';
DELETE FROM workspaces WHERE name='verify-ws2';
DO $$
DECLARE n INT;
BEGIN
SELECT COUNT(*) INTO n FROM audit_logs WHERE workspace_id IS NULL AND user_id = 999999 AND action='DELETE';
IF n <> 1 THEN RAISE EXCEPTION 'audit row did not survive workspace delete (found %)', n; END IF;
    RAISE NOTICE 'ok  audit_logs row survived the workspace delete with workspace_id NULL';
END $$;

-- hard delete cascades: workspace -> dashboards -> widgets, datasets, members
DELETE FROM workspaces WHERE name='verify-ws';
DO $$
DECLARE n INT;
BEGIN
SELECT (SELECT COUNT(*) FROM dashboards WHERE name='verify-dash') + (SELECT COUNT(*) FROM widget_configs WHERE widget_name='w-ok')
           + (SELECT COUNT(*) FROM datasets WHERE dataset_key='verify') INTO n;
IF n <> 0 THEN RAISE EXCEPTION 'cascade left % rows', n; END IF;
    RAISE NOTICE 'ok  workspace delete cascaded';
END $$;

ROLLBACK;