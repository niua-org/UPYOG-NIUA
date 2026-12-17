ALTER TABLE eg_ptr_registration
    ADD COLUMN IF NOT EXISTS additional_info JSONB,
    ADD COLUMN IF NOT EXISTS alternate_mobile_no CHARACTER VARYING(150);
