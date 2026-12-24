-- Gives a REAL (registered) account access to the demo workspace so you can try the API against sample data.
-- Run manually, it is NOT a migration:
--   psql -d <db> -v email=you@example.com -v role=EDITOR -f attach-user-to-demo-workspace.sql
-- role: VIEWER | EDITOR | ADMIN. ADMIN swaps ownership atomically (current ADMIN becomes EDITOR),
-- because a workspace has exactly one ADMIN.
\set ON_ERROR_STOP on
BEGIN;

-- stop early on a wrong role or an unknown email
SELECT :'role' IN ('VIEWER', 'EDITOR', 'ADMIN') AS role_ok,
    EXISTS (SELECT 1 FROM users WHERE email = lower(:'email')) AS user_found \gset
\if :role_ok
\else
    \echo 'role must be VIEWER, EDITOR or ADMIN'
    ROLLBACK;
\quit
\endif
\if :user_found
\else
\echo 'no registered user with that email'
    ROLLBACK;
\quit
\endif

-- ADMIN request: demote the current admin first (otherwise uq_workspace_one_admin would reject the change)
UPDATE workspace_members m SET role = 'EDITOR'
    FROM workspaces w
WHERE m.workspace_id = w.id AND w.name = 'Axlero Demo Workspace' AND m.role = 'ADMIN'
  AND :'role' = 'ADMIN' AND m.user_id <> (SELECT id FROM users WHERE email = lower(:'email'));

INSERT INTO workspace_members (workspace_id, user_id, role)
SELECT w.id, u.id, :'role'
FROM workspaces w, users u
WHERE w.name = 'Axlero Demo Workspace' AND u.email = lower(:'email')
    ON CONFLICT (workspace_id, user_id) DO UPDATE SET role = EXCLUDED.role;

COMMIT;