ALTER TABLE eg_ew_requests ADD COLUMN IF NOT EXISTS user_uuid CHARACTER VARYING(64);
ALTER TABLE eg_ew_requests ADD COLUMN IF NOT EXISTS address_id BIGINT;
ALTER TABLE eg_ew_requests ADD COLUMN IF NOT EXISTS alternate_mobile_no CHARACTER VARYING(256);
ALTER TABLE eg_ew_requests ADD COLUMN IF NOT EXISTS additional_info JSONB;
ALTER TABLE eg_ew_requests ADD COLUMN IF NOT EXISTS payment_mode CHARACTER VARYING(64);

CREATE INDEX IF NOT EXISTS idx_eg_ew_requests_user_uuid ON eg_ew_requests (user_uuid);
CREATE INDEX IF NOT EXISTS idx_eg_ew_requests_address_id ON eg_ew_requests (address_id);

ALTER TABLE IF EXISTS eg_ew_applicantdetails RENAME TO eg_ew_applicantdetails_archive;
ALTER TABLE IF EXISTS eg_ew_address RENAME TO eg_ew_address_archive;
