-- ============================================================================
-- Migration: V20261203213500__add_doc_proofs_to_address_details.sql
-- Description:
--   Adds optional electricity_bill_filestore_id and address_proof_filestore_id
--   to ug_family_address_details.
-- Service: upyog-family-service
-- ============================================================================

ALTER TABLE ug_family_address_details ADD COLUMN IF NOT EXISTS electricity_bill_filestore_id VARCHAR(64);
ALTER TABLE ug_family_address_details ADD COLUMN IF NOT EXISTS address_proof_filestore_id VARCHAR(64);
