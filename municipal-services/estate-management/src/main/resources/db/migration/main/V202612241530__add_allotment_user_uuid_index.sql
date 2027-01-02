-- flyway:executeInTransaction=false
-- Add index on user_uuid in ug_em_allotment_details concurrently so writes are not blocked
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_ug_em_allotment_user_uuid
    ON ug_em_allotment_details (user_uuid);
