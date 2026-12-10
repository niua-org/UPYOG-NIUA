-- Reference the citizen and the personal address in egov-user.
-- Legacy copied columns (applicantName, mobileNumber, emailId and the personal address columns)
-- are kept and not backfilled. All of them are already nullable, so no constraint changes are needed.
-- eg_ptr_registration has no audit table; the renewal audit table does not copy the registration columns.

ALTER TABLE eg_ptr_registration
    ADD COLUMN IF NOT EXISTS user_uuid character varying(64),
    ADD COLUMN IF NOT EXISTS address_id bigint;

CREATE INDEX IF NOT EXISTS idx_eg_ptr_registration_user_uuid
    ON eg_ptr_registration (user_uuid);

CREATE INDEX IF NOT EXISTS idx_eg_ptr_registration_address_id
    ON eg_ptr_registration (address_id);
