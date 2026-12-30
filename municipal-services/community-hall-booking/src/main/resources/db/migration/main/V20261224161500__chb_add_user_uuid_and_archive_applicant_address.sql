ALTER TABLE eg_chb_booking_detail ADD COLUMN IF NOT EXISTS user_uuid CHARACTER VARYING(64);
ALTER TABLE eg_chb_booking_detail ADD COLUMN IF NOT EXISTS address_id BIGINT;
ALTER TABLE eg_chb_booking_detail ADD COLUMN IF NOT EXISTS alternate_mobile_no CHARACTER VARYING(256);
ALTER TABLE eg_chb_booking_detail ADD COLUMN IF NOT EXISTS additional_info JSONB;

ALTER TABLE eg_chb_booking_detail_audit ADD COLUMN IF NOT EXISTS user_uuid CHARACTER VARYING(64);
ALTER TABLE eg_chb_booking_detail_audit ADD COLUMN IF NOT EXISTS address_id BIGINT;
ALTER TABLE eg_chb_booking_detail_audit ADD COLUMN IF NOT EXISTS alternate_mobile_no CHARACTER VARYING(256);
ALTER TABLE eg_chb_booking_detail_audit ADD COLUMN IF NOT EXISTS additional_info JSONB;

CREATE INDEX IF NOT EXISTS idx_eg_chb_booking_detail_user_uuid ON eg_chb_booking_detail (user_uuid);
CREATE INDEX IF NOT EXISTS idx_eg_chb_booking_detail_address_id ON eg_chb_booking_detail (address_id);

ALTER TABLE IF EXISTS eg_chb_address_detail RENAME TO eg_chb_address_detail_archive;
ALTER TABLE IF EXISTS eg_chb_applicant_detail RENAME TO eg_chb_applicant_detail_archive;
