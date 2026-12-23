-- Add extensible JSONB column for storing arbitrary address metadata (e.g., floor, wing, delivery notes)
ALTER TABLE eg_user_address
    ADD COLUMN IF NOT EXISTS additional_info JSONB;
