-- V5 (Stage 4): AUDIT_LOGS is append-only, enforced by the database.
-- Identical copy in db/migration/test. Applies on top of V1-V4, which are never edited.
--
-- Allowed: INSERT, and the single UPDATE that the foreign key's ON DELETE SET NULL performs when a workspace is deleted
-- for good (workspace_id goes from a value to NULL, nothing else changes). Refused: every other UPDATE, every DELETE and
-- TRUNCATE. So history cannot be edited or erased through the application, a stray query or a cascade.
-- (A database owner can still drop these triggers on purpose, e.g. for a retention job; that is a deliberate act.)

CREATE FUNCTION audit_logs_guard() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'UPDATE'
       AND OLD.workspace_id IS NOT NULL AND NEW.workspace_id IS NULL
       AND NEW.id = OLD.id
       AND NEW.user_id IS NOT DISTINCT FROM OLD.user_id
       AND NEW.action = OLD.action
       AND NEW.entity_type = OLD.entity_type
       AND NEW.entity_id = OLD.entity_id
       AND NEW.created_at = OLD.created_at THEN
        RETURN NEW;   -- the ON DELETE SET NULL of fk workspace_id
END IF;
    RAISE EXCEPTION 'audit_logs is append-only (% refused)', TG_OP
        USING ERRCODE = 'integrity_constraint_violation';   -- Spring: DataIntegrityViolationException
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_logs_no_update_delete
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION audit_logs_guard();

CREATE FUNCTION audit_logs_no_truncate() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs is append-only (TRUNCATE refused)'
        USING ERRCODE = 'integrity_constraint_violation';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_logs_no_truncate
    BEFORE TRUNCATE ON audit_logs
    FOR EACH STATEMENT EXECUTE FUNCTION audit_logs_no_truncate();

-- GET /audit-logs?entityType=&entityId= (platform-wide filters)
CREATE INDEX idx_audit_logs_entity ON audit_logs (entity_type, entity_id);
