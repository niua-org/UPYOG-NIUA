ALTER TABLE eg_user
    ALTER COLUMN name SET NOT NULL,
    ALTER COLUMN mobilenumber SET NOT NULL,
    ALTER COLUMN dob SET NOT NULL,
    ALTER COLUMN tenantid SET NOT NULL,
    ALTER COLUMN active SET NOT NULL,
    ADD CONSTRAINT uk_eg_user_name_mobile_dob_tenant_active
        UNIQUE (name, mobilenumber, dob, tenantid, active);
