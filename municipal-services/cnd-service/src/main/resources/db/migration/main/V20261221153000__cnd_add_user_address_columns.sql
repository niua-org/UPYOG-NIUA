CREATE INDEX IF NOT EXISTS idx_ug_cnd_application_details_applicant_detail_id
    ON ug_cnd_application_details (applicant_detail_id);

CREATE INDEX IF NOT EXISTS idx_ug_cnd_application_details_address_detail_id
    ON ug_cnd_application_details (address_detail_id);
