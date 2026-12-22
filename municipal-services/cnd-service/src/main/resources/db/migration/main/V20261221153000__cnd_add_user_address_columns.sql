ALTER TABLE ug_cnd_application_details
    DROP COLUMN IF EXISTS user_uuid,
    DROP COLUMN IF EXISTS address_id,
    DROP COLUMN IF EXISTS alternate_mobile_no;

ALTER TABLE ug_cnd_application_details_audit
    DROP COLUMN IF EXISTS user_uuid,
    DROP COLUMN IF EXISTS address_id,
    DROP COLUMN IF EXISTS alternate_mobile_no;

ALTER TABLE IF EXISTS ug_cnd_applicant_details
    RENAME TO ug_cnd_applicant_details_archive;

ALTER TABLE IF EXISTS ug_cnd_address_details
    RENAME TO ug_cnd_address_details_archive;
