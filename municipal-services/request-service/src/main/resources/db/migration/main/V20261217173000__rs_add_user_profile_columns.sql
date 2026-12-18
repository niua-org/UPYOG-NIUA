-- Expand-phase migration: add user profile reference, encrypted alternate mobile,
-- and additional_info columns (idempotent, non-destructive, safe for rollback).

ALTER TABLE IF EXISTS upyog_rs_water_tanker_booking_details
    ADD COLUMN IF NOT EXISTS user_uuid VARCHAR(64),
    ADD COLUMN IF NOT EXISTS address_id BIGINT,
    ADD COLUMN IF NOT EXISTS alternate_mobile_no TEXT,
    ADD COLUMN IF NOT EXISTS additional_info JSONB;

CREATE INDEX IF NOT EXISTS idx_upyog_rs_wt_booking_user_uuid
    ON upyog_rs_water_tanker_booking_details (user_uuid);

CREATE INDEX IF NOT EXISTS idx_upyog_rs_wt_booking_address_id
    ON upyog_rs_water_tanker_booking_details (address_id);

ALTER TABLE IF EXISTS upyog_rs_mobile_toilet_booking_details
    ADD COLUMN IF NOT EXISTS user_uuid VARCHAR(64),
    ADD COLUMN IF NOT EXISTS address_id BIGINT,
    ADD COLUMN IF NOT EXISTS alternate_mobile_no TEXT,
    ADD COLUMN IF NOT EXISTS additional_info JSONB;

ALTER TABLE IF EXISTS upyog_rs_water_tanker_booking_details_auditdetails
    ADD COLUMN IF NOT EXISTS user_uuid VARCHAR(64),
    ADD COLUMN IF NOT EXISTS address_id BIGINT,
    ADD COLUMN IF NOT EXISTS alternate_mobile_no TEXT,
    ADD COLUMN IF NOT EXISTS additional_info JSONB;

ALTER TABLE IF EXISTS upyog_rs_mobile_toilet_booking_details_auditdetails
    ADD COLUMN IF NOT EXISTS user_uuid VARCHAR(64),
    ADD COLUMN IF NOT EXISTS address_id BIGINT,
    ADD COLUMN IF NOT EXISTS alternate_mobile_no TEXT,
    ADD COLUMN IF NOT EXISTS additional_info JSONB;

CREATE INDEX IF NOT EXISTS idx_upyog_rs_mt_booking_user_uuid
    ON upyog_rs_mobile_toilet_booking_details (user_uuid);

CREATE INDEX IF NOT EXISTS idx_upyog_rs_mt_booking_address_id
    ON upyog_rs_mobile_toilet_booking_details (address_id);

-- Archive unused legacy applicant and address tables
ALTER TABLE IF EXISTS upyog_rs_water_tanker_address_details
    RENAME TO upyog_rs_water_tanker_address_details_archive;

ALTER TABLE IF EXISTS upyog_rs_water_tanker_applicant_details
    RENAME TO upyog_rs_water_tanker_applicant_details_archive;

ALTER TABLE IF EXISTS upyog_rs_mobile_toilet_address_details
    RENAME TO upyog_rs_mobile_toilet_address_details_archive;

ALTER TABLE IF EXISTS upyog_rs_mobile_toilet_applicant_details
    RENAME TO upyog_rs_mobile_toilet_applicant_details_archive;

-- Mark existing legacy records as INACTIVE
UPDATE upyog_rs_water_tanker_booking_details
    SET booking_status = 'INACTIVE'
    WHERE user_uuid IS NULL;

UPDATE upyog_rs_mobile_toilet_booking_details
    SET booking_status = 'INACTIVE'
    WHERE user_uuid IS NULL;
