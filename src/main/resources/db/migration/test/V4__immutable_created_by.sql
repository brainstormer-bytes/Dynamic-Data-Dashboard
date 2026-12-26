-- V4 (Stage 3): created_by_user_id of a workspace and of a dashboard never changes (ER v1.4 R1 / R7, audit trail).
-- The JPA mapping already has updatable = false; this trigger makes the database refuse it too, so a bug, a manual
-- UPDATE or a future code path cannot rewrite who created something. Ownership moves through workspace_members only
-- (POST /workspaces/{id}/transfer-ownership), never through created_by_user_id.
-- Identical copy in db/migration/test. Applies on top of V1-V3, which are never edited.

CREATE FUNCTION forbid_created_by_change() RETURNS trigger AS $$
BEGIN
    IF NEW.created_by_user_id IS DISTINCT FROM OLD.created_by_user_id THEN
        RAISE EXCEPTION 'created_by_user_id of %.% is immutable', TG_TABLE_NAME, OLD.id
            USING ERRCODE = 'integrity_constraint_violation';   -- Spring: DataIntegrityViolationException -> 409
END IF;
RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_workspaces_created_by_immutable
    BEFORE UPDATE OF created_by_user_id ON workspaces
    FOR EACH ROW EXECUTE FUNCTION forbid_created_by_change();

CREATE TRIGGER trg_dashboards_created_by_immutable
    BEFORE UPDATE OF created_by_user_id ON dashboards
    FOR EACH ROW EXECUTE FUNCTION forbid_created_by_change();
