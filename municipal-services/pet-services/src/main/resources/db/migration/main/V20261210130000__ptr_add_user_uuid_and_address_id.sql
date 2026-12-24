-- Reference the citizen and the personal address in egov-user.
-- Legacy registration columns are kept; the legacy address table is archived and never written by new PET flows.
-- All copied registration columns are already nullable, so no constraint changes are needed.
-- eg_ptr_registration has no audit table; the renewal audit table does not copy the registration columns.

DO $$
BEGIN
    IF to_regclass('eg_ptr_address') IS NOT NULL THEN
        IF to_regclass('eg_ptr_address_archive') IS NOT NULL THEN
            RAISE EXCEPTION 'Both eg_ptr_address and eg_ptr_address_archive exist; reconcile them before migration';
        END IF;
        ALTER TABLE eg_ptr_address RENAME TO eg_ptr_address_archive;
    END IF;
END
$$;

ALTER TABLE eg_ptr_registration
    ADD COLUMN IF NOT EXISTS user_uuid character varying(64),
    ADD COLUMN IF NOT EXISTS address_id bigint;

CREATE INDEX IF NOT EXISTS idx_eg_ptr_registration_user_uuid
    ON eg_ptr_registration (user_uuid);

CREATE INDEX IF NOT EXISTS idx_eg_ptr_registration_address_id
    ON eg_ptr_registration (address_id);
