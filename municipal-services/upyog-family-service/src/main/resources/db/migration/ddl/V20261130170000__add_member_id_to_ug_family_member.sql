-- ============================================================================
-- Migration: V20261130170000__add_member_id_to_ug_family_member.sql
-- Description: Add member_id column to ug_family_member so id stores random UUID
--              and member_id stores the generated member business identifier
-- ============================================================================

ALTER TABLE ug_family_member ADD COLUMN IF NOT EXISTS member_id VARCHAR(64);

UPDATE ug_family_member
SET member_id = id
WHERE member_id IS NULL;

CREATE INDEX IF NOT EXISTS idx_ug_family_member_member_id ON ug_family_member(member_id);
