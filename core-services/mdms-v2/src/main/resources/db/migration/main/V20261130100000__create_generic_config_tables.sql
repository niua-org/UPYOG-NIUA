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
ON ug_configs (tenantid, configtype, environment, businessservice, module);

CREATE INDEX IF NOT EXISTS idx_ug_configs_theme_search
ON ug_configs (tenantid, themetype, status, isactive)
WHERE configtype = 'THEME';

CREATE TABLE IF NOT EXISTS ug_configs_audit (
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
    additionaldetails JSONB,
    operation VARCHAR(50) NOT NULL
);

INSERT INTO ug_configs (
    id, tenantid, themetype, configtype, themename, config,
    isactive, status, workflowid, createdby, createdtime,
    lastmodifiedby, lastmodifiedtime, environment
)
SELECT
    id, tenantid, themetype, 'THEME', themename, config,
    isactive, status, workflowid, createdby, createdtime,
    lastmodifiedby, lastmodifiedtime, 'PROD'
FROM ug_theme_config
ON CONFLICT (id) DO NOTHING;

INSERT INTO ug_configs_audit (
    id, tenantid, themetype, configtype, themename, config,
    isactive, status, workflowid, createdby, createdtime,
    lastmodifiedby, lastmodifiedtime, environment, operation
)
SELECT
    id, tenantid, themetype, 'THEME', themename, config,
    isactive, status, workflowid, createdby, createdtime,
    lastmodifiedby, lastmodifiedtime, 'PROD', operation
FROM ug_theme_config_audit
ON CONFLICT (id) DO NOTHING;
