-- ============================================================================
-- Pet Clinic database - week16_test_db.sql (WEBDEV2 + INFOMAN1 Week 16 / F4)
-- Dedicated DISPOSABLE test database for automated integration tests and UAT.
-- Never point Week 16 failure/rollback tests at the development DB webdev2_clinic.
--
-- RUN THIS FILE FIRST (as the MySQL administrator, e.g. root). It needs no tables, so the order below works:
--   1. Copy it to db/week16_test_db.local.sql (git-ignored) and replace <TEST_DB_PASSWORD> and
--      <TEST_REPORT_PASSWORD> with passwords of your own. Never commit real passwords.
--   2. mysql -u root -p < db/week16_test_db.local.sql         (creates the database and the two users)
--   3. Load the shared scripts into the TEST database only, in this order:
--        mysql -u root -p webdev2_clinic_test < db/schema.sql
--        mysql -u root -p webdev2_clinic_test < db/seed.sql
--        mysql -u root -p webdev2_clinic_test < db/views.sql
--        mysql -u root -p webdev2_clinic_test < db/week15_auth.sql
--   4. Put the test password in .env.test (git-ignored); variable names are in .env.example.
--
-- Why database-level grants: a table-level GRANT fails with ERROR 1146 while the table does not exist yet.
-- The test account still gets DML only (no CREATE/ALTER/DROP, no GRANT OPTION) and only on the disposable
-- database; it has no privileges at all on webdev2_clinic.
-- ============================================================================

CREATE DATABASE IF NOT EXISTS webdev2_clinic_test CHARACTER SET utf8mb4;

-- Test-runner account: SELECT/INSERT/UPDATE/DELETE on webdev2_clinic_test only.
CREATE USER IF NOT EXISTS 'clinic_test'@'localhost' IDENTIFIED BY '<TEST_DB_PASSWORD>';
GRANT SELECT, INSERT, UPDATE, DELETE ON webdev2_clinic_test.* TO 'clinic_test'@'localhost';

-- Read-only report account on the test database (INFOMAN1 week 16 privilege verification).
CREATE USER IF NOT EXISTS 'clinic_report_test'@'localhost' IDENTIFIED BY '<TEST_REPORT_PASSWORD>';
GRANT SELECT ON webdev2_clinic_test.* TO 'clinic_report_test'@'localhost';
-- OPTIONAL tightening to the report view only (run these two lines AFTER db/views.sql has been loaded):
--   REVOKE SELECT ON webdev2_clinic_test.* FROM 'clinic_report_test'@'localhost';
--   GRANT  SELECT ON webdev2_clinic_test.v_pet_vaccination_report TO 'clinic_report_test'@'localhost';

SHOW GRANTS FOR 'clinic_test'@'localhost';
SHOW GRANTS FOR 'clinic_report_test'@'localhost';
