-- Sample / demo data (replaces the removed seed package).
--
-- OPT-IN: this folder is only read when the Spring profile sample-client or sample-test is active
-- (see application-sample-*.yml). It is a Flyway REPEATABLE migration (R__): it runs after all versioned
-- migrations, whatever their version, and again only when this file changes. It is idempotent, so a re-run
-- never duplicates rows.
--
-- Safety: the demo owner is INACTIVE and has a password value that is not a BCrypt hash, so nobody can log in
-- as it. To see the demo workspace with a real account, run docs/stage1/attach-user-to-demo-workspace.sql.
--
-- Data is deterministic (no random()), so later stages can assert exact query results:
--   240 sales rows, 5 regions, 6 products, sale_date between 2026-01-01 and 2026-11-24.

DO $$
DECLARE
v_user      BIGINT;
    v_workspace BIGINT;
    v_dataset   BIGINT;
    v_dashboard UUID;
BEGIN
    -- demo owner (cannot log in)
INSERT INTO users (email, display_name, password, status)
VALUES ('demo.owner@axlero.demo', 'Demo Owner', '!no-login-demo-account', 'INACTIVE')
    ON CONFLICT (email) DO NOTHING;
SELECT id INTO v_user FROM users WHERE email = 'demo.owner@axlero.demo';

-- workspace + its single ADMIN
SELECT id INTO v_workspace FROM workspaces WHERE created_by_user_id = v_user AND name = 'Axlero Demo Workspace';
IF v_workspace IS NULL THEN
        INSERT INTO workspaces (created_by_user_id, name) VALUES (v_user, 'Axlero Demo Workspace')
        RETURNING id INTO v_workspace;
END IF;
INSERT INTO workspace_members (workspace_id, user_id, role) VALUES (v_workspace, v_user, 'ADMIN')
    ON CONFLICT (workspace_id, user_id) DO NOTHING;

-- dataset "sales" + column allowlist (column_name = SalesRecord attribute name)
INSERT INTO datasets (workspace_id, dataset_key, name, description)
VALUES (v_workspace, 'sales', 'Sales', 'Demo sales records')
    ON CONFLICT (workspace_id, dataset_key) DO NOTHING;
SELECT id INTO v_dataset FROM datasets WHERE workspace_id = v_workspace AND dataset_key = 'sales';

INSERT INTO dataset_columns (dataset_id, column_name, label, data_type, groupable, filterable, allowed_aggregations)
VALUES (v_dataset, 'region',   'Region',    'STRING', TRUE,  TRUE, 'COUNT'),
       (v_dataset, 'product',  'Product',   'STRING', TRUE,  TRUE, 'COUNT'),
       (v_dataset, 'amount',   'Amount',    'NUMBER', FALSE, TRUE, 'SUM,AVG,MIN,MAX,COUNT'),
       (v_dataset, 'quantity', 'Quantity',  'NUMBER', FALSE, TRUE, 'SUM,AVG,MIN,MAX,COUNT'),
       (v_dataset, 'saleDate', 'Sale date', 'DATE',   TRUE,  TRUE, 'COUNT')
    ON CONFLICT (dataset_id, column_name) DO NOTHING;

-- sales rows, only if the dataset has none yet
IF NOT EXISTS (SELECT 1 FROM sales_records WHERE dataset_id = v_dataset) THEN
        INSERT INTO sales_records (dataset_id, region, product, amount, quantity, sale_date)
SELECT v_dataset,
       (ARRAY ['North', 'South', 'East', 'West', 'Central'])[1 + (g % 5)],
               (ARRAY ['Laptop', 'Phone', 'Tablet', 'Monitor', 'Keyboard', 'Headset'])[1 + (g % 6)],
               ROUND(50 + ((g * 37) % 950) + ((g * 13) % 100) / 100.0, 2),
               1 + ((g * 7) % 20),
               DATE '2026-01-01' + ((g * 3) % 330)
FROM generate_series(0, 239) AS g;
END IF;

    -- one dashboard with three widgets
SELECT id INTO v_dashboard FROM dashboards WHERE workspace_id = v_workspace AND name = 'Sales Overview';
IF v_dashboard IS NULL THEN
        INSERT INTO dashboards (workspace_id, created_by_user_id, name, description)
        VALUES (v_workspace, v_user, 'Sales Overview', 'Demo dashboard')
        RETURNING id INTO v_dashboard;
END IF;

INSERT INTO widget_configs (dashboard_id, workspace_id, dataset_id, widget_name, chart_type, metric_column_key,
                            aggregation, group_by_column_key, date_bucket, filters_json,
                            position_x, position_y, position_w, position_h)
SELECT v_dashboard, v_workspace, v_dataset, w.name, w.chart, w.metric, w.agg, w.grp, w.bucket, '[]',
       w.x, w.y, w.w, w.h
FROM (VALUES ('Total revenue',     'KPI',  'amount', 'SUM', NULL,       NULL,    0, 0, 4, 2),
             ('Revenue by region', 'BAR',  'amount', 'SUM', 'region',   NULL,    4, 0, 8, 4),
             ('Revenue by month',  'LINE', 'amount', 'SUM', 'saleDate', 'MONTH', 0, 2, 12, 4))
         AS w(name, chart, metric, agg, grp, bucket, x, y, w, h)
WHERE NOT EXISTS (SELECT 1 FROM widget_configs c WHERE c.dashboard_id = v_dashboard AND c.widget_name = w.name);
END $$;