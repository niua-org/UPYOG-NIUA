ALTER TABLE eg_ptr_registration
    ADD COLUMN IF NOT EXISTS additional_info JSONB;
