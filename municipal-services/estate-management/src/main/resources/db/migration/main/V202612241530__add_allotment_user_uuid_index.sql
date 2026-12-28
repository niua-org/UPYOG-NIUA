-- Add index on user_uuid in ug_em_allotment_details for profile-scoped queries and backfill
CREATE INDEX IF NOT EXISTS idx_ug_em_allotment_user_uuid
    ON ug_em_allotment_details (user_uuid);
