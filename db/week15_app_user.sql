-- ============================================================================
-- Pet Clinic database - week15_app_user.sql    (WEBDEV2 week 15 / F3; the same idea is graded in INFOMAN1)
-- Run this as a MySQL administrator (for example root) ONCE. The application then connects as clinic_app
-- instead of root.   mysql -u root -p < db/week15_app_user.sql
--
-- BEFORE running: replace the placeholder password and (if different) the database name webdev2_clinic.
-- Never commit the real password. It belongs only in my local .env file (DB_PASSWORD).
-- ============================================================================

CREATE USER IF NOT EXISTS 'clinic_app'@'localhost' IDENTIFIED BY 'CHANGE-ME-use-a-long-random-password';

-- Least privilege: only what the Spring Boot code really does with each table.
GRANT SELECT, INSERT, UPDATE, DELETE ON webdev2_clinic.app_user   TO 'clinic_app'@'localhost'; -- owners: full CRUD
GRANT SELECT, INSERT, UPDATE, DELETE ON webdev2_clinic.pet        TO 'clinic_app'@'localhost'; -- pets: full CRUD
GRANT SELECT, UPDATE                 ON webdev2_clinic.vaccine    TO 'clinic_app'@'localhost'; -- read + stock change only
GRANT SELECT, INSERT                 ON webdev2_clinic.vaccination_record TO 'clinic_app'@'localhost'; -- history is never edited or deleted
GRANT SELECT                         ON webdev2_clinic.staff_account TO 'clinic_app'@'localhost'; -- the app can READ accounts, not change them
GRANT SELECT ON webdev2_clinic.v_pet_vaccination_report TO 'clinic_app'@'localhost';
GRANT SELECT ON webdev2_clinic.v_vaccine_stock_usage    TO 'clinic_app'@'localhost';
-- No DROP, no ALTER, no CREATE, no GRANT OPTION, no access to other databases.

-- ---- Only while I create or reset the two test accounts (see checkpoint.md, step "Provision accounts") ----
-- GRANT INSERT, UPDATE ON webdev2_clinic.staff_account TO 'clinic_app'@'localhost';
--   ... run the provisioning command ...
-- REVOKE INSERT, UPDATE ON webdev2_clinic.staff_account FROM 'clinic_app'@'localhost';

-- ---- Verification (the output is my evidence) ----
SHOW GRANTS FOR 'clinic_app'@'localhost';
