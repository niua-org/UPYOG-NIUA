CREATE TABLE IF NOT EXISTS ug_configs (
    id UUID PRIMARY KEY,
    tenantid VARCHAR(256) NOT NULL,
    themetype VARCHAR(100),
    configtype VARCHAR(100) NOT NULL,
    themename VARCHAR(255),
    config JSONB NOT NULL,
    isactive BOOLEAN DEFAULT FALSE,
    status VARCHAR(50) NOT NULL,
    workflowid VARCHAR(256),
    createdby VARCHAR(256),
    createdtime BIGINT,
    lastmodifiedby VARCHAR(256),
    lastmodifiedtime BIGINT,
    environment VARCHAR(100) NOT NULL DEFAULT 'PROD',
    businessservice VARCHAR(256),
    module VARCHAR(256),
    additionaldetails JSONB
);

CREATE INDEX IF NOT EXISTS idx_ug_configs_scope
ON ug_configs (tenantid, configtype, UPPER(environment), businessservice, module);

CREATE INDEX IF NOT EXISTS idx_ug_configs_theme_search
ON ug_configs (tenantid, themetype, status, isactive)
WHERE configtype = 'THEME';

CREATE UNIQUE INDEX IF NOT EXISTS uq_ug_configs_active_theme
ON ug_configs (tenantid, environment, themetype)
WHERE configtype = 'THEME' AND isactive = TRUE;

CREATE UNIQUE INDEX IF NOT EXISTS uq_ug_configs_theme_name
ON ug_configs (tenantid, environment, themetype, LOWER(themename))
WHERE configtype = 'THEME' AND themename IS NOT NULL;

CREATE TABLE IF NOT EXISTS ug_configs_audit (
    id UUID PRIMARY KEY,
    configid UUID,
    tenantid VARCHAR(256) NOT NULL,
    themetype VARCHAR(100),
    configtype VARCHAR(100) NOT NULL,
    themename VARCHAR(255),
    config JSONB NOT NULL,
    isactive BOOLEAN DEFAULT FALSE,
    status VARCHAR(50) NOT NULL,
    workflowid VARCHAR(256),
    createdby VARCHAR(256),
    createdtime BIGINT,
    lastmodifiedby VARCHAR(256),
    lastmodifiedtime BIGINT,
    environment VARCHAR(100) NOT NULL DEFAULT 'PROD',
    businessservice VARCHAR(256),
    module VARCHAR(256),
    additionaldetails JSONB,
    operation VARCHAR(50) NOT NULL
);

ALTER TABLE ug_configs_audit
    ADD COLUMN IF NOT EXISTS configid UUID;

UPDATE ug_configs_audit
SET configid = id
WHERE configid IS NULL;

CREATE INDEX IF NOT EXISTS idx_ug_configs_audit_configid
ON ug_configs_audit (configid, createdtime);

INSERT INTO ug_configs (
    id, tenantid, themetype, configtype, themename, config,
    isactive, status, workflowid, createdby, createdtime,
    lastmodifiedby, lastmodifiedtime, environment, businessservice, module
)
SELECT
    id, tenantid, themetype, 'THEME', themename, config,
    isactive, status, workflowid, createdby, createdtime,
    lastmodifiedby, lastmodifiedtime, 'PROD', 'THEME_CONFIG', 'MDMS'
FROM ug_theme_config
ON CONFLICT (id) DO NOTHING;

INSERT INTO ug_configs_audit (
    id, configid, tenantid, themetype, configtype, themename, config,
    isactive, status, workflowid, createdby, createdtime,
    lastmodifiedby, lastmodifiedtime, environment, operation
)
SELECT
    id, id, tenantid, themetype, 'THEME', themename, config,
    isactive, status, workflowid, createdby, createdtime,
    lastmodifiedby, lastmodifiedtime, 'PROD', operation
FROM ug_theme_config_audit
ON CONFLICT (id) DO NOTHING;
