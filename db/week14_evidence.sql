-- ============================================================================
-- Week 14 evidence queries (read-only). Run these BEFORE and AFTER each workflow test and screenshot both.
-- Usage: mysql -u <user> -p webdev2_clinic < db/week14_evidence.sql
-- ============================================================================

-- 1. Stock and number of vaccination records (the two tables the workflow changes)
SELECT id, name, stock_doses FROM vaccine ORDER BY id;
SELECT COUNT(*) AS vaccination_records, MAX(id) AS highest_record_id FROM vaccination_record;

-- 2. History of one pet (change the pet id to the one used in the test)
SELECT vr.id, vr.pet_id, v.name AS vaccine, vr.dose_number, vr.date_given
FROM vaccination_record vr JOIN vaccine v ON v.id = vr.vaccine_id
WHERE vr.pet_id = 3
ORDER BY vr.date_given, vr.dose_number;

-- 3. Owners and pets (used by the CRUD and delete-policy cases)
SELECT id, username, email, created_at FROM app_user ORDER BY id;
SELECT id, owner_id, name, species, micro_chip_number, contact_email FROM pet ORDER BY id;

-- 4. Consistency check after any number of successful vaccinations (should be 0 rows for the seed vaccines
--    if no stock was ever added or removed by hand):
--    stock now = seed stock - records created since the seed
SELECT v.id, v.name, v.stock_doses, COUNT(vr.id) AS total_records
FROM vaccine v LEFT JOIN vaccination_record vr ON vr.vaccine_id = v.id
GROUP BY v.id, v.name, v.stock_doses ORDER BY v.id;
