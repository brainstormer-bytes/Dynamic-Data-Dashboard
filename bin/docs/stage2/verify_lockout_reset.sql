-- Stage 2: the exact UPDATE/DELETE statements used by UserRepository and PasswordResetTokenRepository,
-- run against a database that has V1-V3. Everything is rolled back at the end.
--   psql -v ON_ERROR_STOP=1 -d <scratch-or-test-db> -f verify_lockout_reset.sql
BEGIN;

CREATE FUNCTION pg_temp.expect(actual TEXT, wanted TEXT, what TEXT) RETURNS void AS $$
BEGIN
    IF actual IS DISTINCT FROM wanted THEN
        RAISE EXCEPTION 'FAILED % : got [%], wanted [%]', what, actual, wanted;
END IF;
    RAISE NOTICE 'ok  %', what;
END $$ LANGUAGE plpgsql;

INSERT INTO users (email, display_name, password, status) VALUES
                                                              ('v2.active@x.test','A','h','ACTIVE'), ('v2.susp@x.test','S','h','SUSPENDED'), ('v2.inact@x.test','I','h','INACTIVE');

-- recordFailedLogin(email, 5): counts, 5th failure locks, later failures change nothing
DO $$
DECLARE i INT; r INT;
BEGIN
FOR i IN 1..4 LOOP
UPDATE users SET failed_login_attempts = failed_login_attempts + 1,
                 status = CASE WHEN failed_login_attempts + 1 >= 5 THEN 'LOCKED' ELSE status END
WHERE email = 'v2.active@x.test' AND status = 'ACTIVE';
END LOOP;
  PERFORM pg_temp.expect((SELECT status FROM users WHERE email='v2.active@x.test'), 'ACTIVE', 'still ACTIVE after 4 failures');
UPDATE users SET failed_login_attempts = failed_login_attempts + 1,
                 status = CASE WHEN failed_login_attempts + 1 >= 5 THEN 'LOCKED' ELSE status END
WHERE email = 'v2.active@x.test' AND status = 'ACTIVE';
PERFORM pg_temp.expect((SELECT status FROM users WHERE email='v2.active@x.test'), 'LOCKED', '5th failure locks');
UPDATE users SET failed_login_attempts = failed_login_attempts + 1,
                 status = CASE WHEN failed_login_attempts + 1 >= 5 THEN 'LOCKED' ELSE status END
WHERE email = 'v2.active@x.test' AND status = 'ACTIVE';
GET DIAGNOSTICS r = ROW_COUNT;
PERFORM pg_temp.expect(r::text, '0', '6th failure on a LOCKED account matches no row');
  PERFORM pg_temp.expect((SELECT failed_login_attempts::text FROM users WHERE email='v2.active@x.test'), '5', 'counter stays 5');

UPDATE users SET failed_login_attempts = failed_login_attempts + 1,
                 status = CASE WHEN failed_login_attempts + 1 >= 5 THEN 'LOCKED' ELSE status END
WHERE email IN ('v2.susp@x.test','v2.inact@x.test','v2.nobody@x.test') AND status = 'ACTIVE';
GET DIAGNOSTICS r = ROW_COUNT;
PERFORM pg_temp.expect(r::text, '0', 'SUSPENDED / INACTIVE / unknown e-mail are never touched');
END $$;

-- applyPasswordReset: LOCKED -> ACTIVE, SUSPENDED stays, counter 0, hash replaced
UPDATE users SET password = 'NEWHASH', failed_login_attempts = 0,
                 status = CASE WHEN status = 'LOCKED' THEN 'ACTIVE' ELSE status END
WHERE email IN ('v2.active@x.test', 'v2.susp@x.test');
SELECT pg_temp.expect((SELECT status FROM users WHERE email='v2.active@x.test'), 'ACTIVE', 'reset unlocks LOCKED');
SELECT pg_temp.expect((SELECT status FROM users WHERE email='v2.susp@x.test'), 'SUSPENDED', 'reset keeps SUSPENDED');
SELECT pg_temp.expect((SELECT password FROM users WHERE email='v2.susp@x.test'), 'NEWHASH', 'password replaced');

-- deleteIfValid: single use, 15 minutes
INSERT INTO password_reset_tokens (user_id, token_hash, created_at)
SELECT id, repeat('a',64), now() FROM users WHERE email='v2.active@x.test';
INSERT INTO password_reset_tokens (user_id, token_hash, created_at)
SELECT id, repeat('b',64), now() - interval '16 minutes' FROM users WHERE email='v2.active@x.test';
DO $$
DECLARE r INT;
BEGIN
DELETE FROM password_reset_tokens WHERE token_hash = repeat('a',64) AND created_at > now() - interval '15 minutes';
GET DIAGNOSTICS r = ROW_COUNT; PERFORM pg_temp.expect(r::text, '1', 'first use of a fresh token');
DELETE FROM password_reset_tokens WHERE token_hash = repeat('a',64) AND created_at > now() - interval '15 minutes';
GET DIAGNOSTICS r = ROW_COUNT; PERFORM pg_temp.expect(r::text, '0', 'second use of the same token');
DELETE FROM password_reset_tokens WHERE token_hash = repeat('b',64) AND created_at > now() - interval '15 minutes';
GET DIAGNOSTICS r = ROW_COUNT; PERFORM pg_temp.expect(r::text, '0', 'a 16-minute-old token');
END $$;

ROLLBACK;
