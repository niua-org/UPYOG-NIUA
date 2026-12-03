-- ============================================================================
-- Migration: V20261202221500__create_family_address_and_member_detail_tables.sql
-- Description:
--   Creates 6 detail tables:
--     1. ug_family_address_details (household addresses & electricity details)
--     2. ug_family_member_bank_details (member bank accounts by member_id)
--     3. ug_family_member_agriculture_land_details (member agricultural land by member_id)
--     4. ug_family_member_educational_details (member education records by member_id)
--     5. ug_family_member_pob_details (member place-of-birth & state residency by member_id)
--     6. ug_family_member_relation_details (father/mother/spouse details by member_id)
--   Alters 4 existing tables (+ audit tables where applicable):
--     7. ug_family / ug_family_audit (adds occupation)
--     8. ug_family_member (adds residing_in_india, marital_status, voter & divyang details)
--     9. ug_family_document (replaces family_id with owner_id, owner_type, additional_details)
--    10. ug_user_income / ug_user_income_audit (renames occupation -> source_of_income, adds has_pan_card)
-- Service: upyog-family-service
-- ============================================================================

-- 1. Family Address Details (Household-level List per family_id)
CREATE TABLE IF NOT EXISTS ug_family_address_details (
    id VARCHAR(64) PRIMARY KEY,
    family_id VARCHAR(64) NOT NULL REFERENCES ug_family(family_id),
    address_type VARCHAR(64),
    house_no VARCHAR(100) NOT NULL,
    address_line_1 VARCHAR(100) NOT NULL,
    address_line_2 VARCHAR(100),
    street_name VARCHAR(100),
    landmark VARCHAR(100),
    city VARCHAR(100) NOT NULL,
    city_code VARCHAR(10),
    locality VARCHAR(100) NOT NULL,
    locality_code VARCHAR(30),
    pincode VARCHAR(12) NOT NULL,
    owns_residence_property BOOLEAN,
    electricity_consumer_no VARCHAR(64),
    electricity_provider VARCHAR(128),
    property_ownership VARCHAR(32),
    electricity_consumer_source VARCHAR(32),
    additional_details JSONB,
    created_by VARCHAR(64),
    created_time BIGINT,
    last_modified_by VARCHAR(64),
    last_modified_time BIGINT
);

CREATE INDEX IF NOT EXISTS idx_ug_family_address_family_id ON ug_family_address_details(family_id);

-- 2. Family Member Bank Details (Member-level List keyed by ug_family_member.member_id business ID, distinct from ug_family_member.id PK and user_uuid)
CREATE TABLE IF NOT EXISTS ug_family_member_bank_details (
    id VARCHAR(64) PRIMARY KEY,
    member_id VARCHAR(64) NOT NULL,
    account_no VARCHAR(256),
    ifsc_code VARCHAR(32),
    bank_name VARCHAR(128),
    bank_branch_name VARCHAR(128),
    account_holder_name VARCHAR(128),
    additional_details JSONB,
    created_by VARCHAR(64),
    created_time BIGINT,
    last_modified_by VARCHAR(64),
    last_modified_time BIGINT
);

CREATE INDEX IF NOT EXISTS idx_ug_family_member_bank_member_id ON ug_family_member_bank_details(member_id);

-- 3. Family Member Agriculture Land Details (Member-level List per member_id)
CREATE TABLE IF NOT EXISTS ug_family_member_agriculture_land_details (
    id VARCHAR(64) PRIMARY KEY,
    member_id VARCHAR(64) NOT NULL,
    owns_agricultural_land BOOLEAN NOT NULL,
    located_in_state BOOLEAN,
    district VARCHAR(128),
    block_town VARCHAR(128),
    ward_village VARCHAR(128),
    land_unit VARCHAR(64),
    land_value VARCHAR(128),
    additional_details JSONB,
    created_by VARCHAR(64),
    created_time BIGINT,
    last_modified_by VARCHAR(64),
    last_modified_time BIGINT
);

CREATE INDEX IF NOT EXISTS idx_ug_family_member_agri_land_member_id ON ug_family_member_agriculture_land_details(member_id);

-- 4. Family Member Educational Details (Member-level List per member_id)
CREATE TABLE IF NOT EXISTS ug_family_member_educational_details (
    id VARCHAR(64) PRIMARY KEY,
    member_id VARCHAR(64) NOT NULL,
    education_qualification VARCHAR(128) NOT NULL,
    institution_name VARCHAR(256),
    passing_year VARCHAR(32),
    additional_details JSONB,
    created_by VARCHAR(64),
    created_time BIGINT,
    last_modified_by VARCHAR(64),
    last_modified_time BIGINT
);

CREATE INDEX IF NOT EXISTS idx_ug_family_member_edu_member_id ON ug_family_member_educational_details(member_id);

-- 5. Family Member Place of Birth Details (Member-level List per member_id)
CREATE TABLE IF NOT EXISTS ug_family_member_pob_details (
    id VARCHAR(64) PRIMARY KEY,
    member_id VARCHAR(64) NOT NULL,
    area_type VARCHAR(16) NOT NULL,
    city VARCHAR(128),
    district VARCHAR(128),
    locality VARCHAR(128),
    village VARCHAR(128),
    residing_in_state_since VARCHAR(64),
    additional_details JSONB,
    created_by VARCHAR(64),
    created_time BIGINT,
    last_modified_by VARCHAR(64),
    last_modified_time BIGINT
);

CREATE INDEX IF NOT EXISTS idx_ug_family_member_pob_member_id ON ug_family_member_pob_details(member_id);

-- 6. Family Member Relation Details (Member-level List per member_id)
CREATE TABLE IF NOT EXISTS ug_family_member_relation_details (
    id VARCHAR(64) PRIMARY KEY,
    member_id VARCHAR(64) NOT NULL,
    relation_type VARCHAR(32) NOT NULL,
    is_alive BOOLEAN NOT NULL,
    first_name VARCHAR(128) NOT NULL,
    last_name VARCHAR(128),
    aadhaar_number VARCHAR(256),
    death_date DATE,
    additional_details JSONB,
    created_by VARCHAR(64),
    created_time BIGINT,
    last_modified_by VARCHAR(64),
    last_modified_time BIGINT
);

CREATE INDEX IF NOT EXISTS idx_ug_family_member_relation_member_id ON ug_family_member_relation_details(member_id);

-- 7. Alter ug_family & ug_family_audit (Add occupation)
ALTER TABLE ug_family ADD COLUMN IF NOT EXISTS occupation VARCHAR(128);
ALTER TABLE ug_family_audit ADD COLUMN IF NOT EXISTS occupation VARCHAR(128);

-- 8. Alter ug_family_member (Residing in India, Marital Status, Voter, Divyang)
ALTER TABLE ug_family_member ADD COLUMN IF NOT EXISTS residing_in_india BOOLEAN;
ALTER TABLE ug_family_member ADD COLUMN IF NOT EXISTS marital_status VARCHAR(32);
ALTER TABLE ug_family_member ADD COLUMN IF NOT EXISTS is_voter_in_state BOOLEAN DEFAULT FALSE;
ALTER TABLE ug_family_member ADD COLUMN IF NOT EXISTS voter_id_number VARCHAR(64);
ALTER TABLE ug_family_member ADD COLUMN IF NOT EXISTS voter_id_issue_date DATE;
ALTER TABLE ug_family_member ADD COLUMN IF NOT EXISTS voter_electoral_registration_officer VARCHAR(128);
ALTER TABLE ug_family_member ADD COLUMN IF NOT EXISTS is_divyang BOOLEAN DEFAULT FALSE;
ALTER TABLE ug_family_member ADD COLUMN IF NOT EXISTS divyang_type VARCHAR(32);
ALTER TABLE ug_family_member ADD COLUMN IF NOT EXISTS divyang_percentage NUMERIC(5,2);
ALTER TABLE ug_family_member ADD COLUMN IF NOT EXISTS divyang_certificate_issued_by VARCHAR(128);
ALTER TABLE ug_family_member ADD COLUMN IF NOT EXISTS divyang_certificate_validity DATE;

-- 9. Alter ug_family_document (Replace family_id with owner_id + owner_type + additional_details)
ALTER TABLE ug_family_document ADD COLUMN IF NOT EXISTS owner_id VARCHAR(64);
ALTER TABLE ug_family_document ADD COLUMN IF NOT EXISTS owner_type VARCHAR(64);
ALTER TABLE ug_family_document ADD COLUMN IF NOT EXISTS additional_details JSONB;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_name = 'ug_family_document' AND column_name = 'family_id'
    ) THEN
        UPDATE ug_family_document
        SET owner_id = COALESCE(owner_id, family_id),
            owner_type = COALESCE(owner_type, 'FAMILY')
        WHERE owner_id IS NULL OR owner_type IS NULL;
    END IF;
END $$;

ALTER TABLE ug_family_document ALTER COLUMN owner_id SET NOT NULL;
ALTER TABLE ug_family_document ALTER COLUMN owner_type SET NOT NULL;
DROP INDEX IF EXISTS idx_ug_family_document_family_id;
ALTER TABLE ug_family_document DROP COLUMN IF EXISTS family_id CASCADE;
CREATE INDEX IF NOT EXISTS idx_ug_family_document_owner ON ug_family_document(owner_id, owner_type);

-- 10. Alter ug_user_income & ug_user_income_audit (occupation -> source_of_income, has_pan_card, nullable fields)
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_name = 'ug_user_income' AND column_name = 'occupation'
    ) AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_name = 'ug_user_income' AND column_name = 'source_of_income'
    ) THEN
        ALTER TABLE ug_user_income RENAME COLUMN occupation TO source_of_income;
    END IF;

    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_name = 'ug_user_income_audit' AND column_name = 'occupation'
    ) AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_name = 'ug_user_income_audit' AND column_name = 'source_of_income'
    ) THEN
        ALTER TABLE ug_user_income_audit RENAME COLUMN occupation TO source_of_income;
    END IF;
END $$;

ALTER TABLE ug_user_income ADD COLUMN IF NOT EXISTS has_pan_card BOOLEAN DEFAULT FALSE;
ALTER TABLE ug_user_income_audit ADD COLUMN IF NOT EXISTS has_pan_card BOOLEAN DEFAULT FALSE;

ALTER TABLE ug_user_income ALTER COLUMN annual_income DROP NOT NULL;
ALTER TABLE ug_user_income ALTER COLUMN identifier_type DROP NOT NULL;
ALTER TABLE ug_user_income ALTER COLUMN source_of_income DROP NOT NULL;

ALTER TABLE ug_user_income_audit ALTER COLUMN annual_income DROP NOT NULL;
ALTER TABLE ug_user_income_audit ALTER COLUMN identifier_type DROP NOT NULL;
ALTER TABLE ug_user_income_audit ALTER COLUMN source_of_income DROP NOT NULL;
