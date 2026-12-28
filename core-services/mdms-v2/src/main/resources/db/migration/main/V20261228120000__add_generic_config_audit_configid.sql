ALTER TABLE ug_configs_audit
    ADD COLUMN IF NOT EXISTS configid UUID;

CREATE INDEX IF NOT EXISTS idx_ug_configs_audit_configid
    ON ug_configs_audit (configid, createdtime);
