CREATE INDEX IF NOT EXISTS idx_ug_cnd_application_details_applicant_detail_id
    ON ug_cnd_application_details (applicant_detail_id);

CREATE INDEX IF NOT EXISTS idx_ug_cnd_application_details_address_detail_id
    ON ug_cnd_application_details (address_detail_id);

ALTER TABLE IF EXISTS ug_cnd_applicant_details
    RENAME TO ug_cnd_applicant_details_archive;

ALTER TABLE IF EXISTS ug_cnd_address_details
    RENAME TO ug_cnd_address_details_archive;
