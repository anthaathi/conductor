-- Composite tenant keys for execution and skill tables.
-- Rebuilds tables that previously got a tenant_id column (V7) or none (V4 skill tables)
-- so resource identity is unique per tenant. Existing rows backfill to 'default'.

PRAGMA foreign_keys = OFF;

-- workflow: PK (tenant_id, workflow_id)
CREATE TABLE workflow_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    workflow_id TEXT NOT NULL,
    correlation_id TEXT,
    json_data TEXT NOT NULL,
    created_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    modified_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, workflow_id)
);
INSERT INTO workflow_tenant (tenant_id, workflow_id, correlation_id, json_data, created_on, modified_on)
SELECT tenant_id, workflow_id, correlation_id, json_data, created_on, modified_on FROM workflow;
DROP TABLE workflow;
ALTER TABLE workflow_tenant RENAME TO workflow;
CREATE INDEX idx_workflow_correlation ON workflow (tenant_id, correlation_id);
CREATE INDEX idx_workflow_tenant_id ON workflow (tenant_id, workflow_id);

-- task: PK (tenant_id, task_id)
CREATE TABLE task_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    task_id TEXT NOT NULL,
    json_data TEXT NOT NULL,
    created_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    modified_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, task_id)
);
INSERT INTO task_tenant (tenant_id, task_id, json_data, created_on, modified_on)
SELECT tenant_id, task_id, json_data, created_on, modified_on FROM task;
DROP TABLE task;
ALTER TABLE task_tenant RENAME TO task;
CREATE INDEX idx_task_tenant_id ON task (tenant_id, task_id);

-- event_execution: PK (tenant_id, event_handler_name, event_name, message_id, execution_id)
CREATE TABLE event_execution_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    event_handler_name TEXT NOT NULL,
    event_name TEXT NOT NULL,
    execution_id TEXT NOT NULL,
    message_id TEXT NOT NULL,
    json_data TEXT NOT NULL,
    created_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    modified_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, event_handler_name, event_name, message_id, execution_id)
);
INSERT INTO event_execution_tenant (tenant_id, event_handler_name, event_name, execution_id, message_id, json_data, created_on, modified_on)
SELECT tenant_id, event_handler_name, event_name, execution_id, message_id, json_data, created_on, modified_on FROM event_execution;
DROP TABLE event_execution;
ALTER TABLE event_execution_tenant RENAME TO event_execution;
CREATE INDEX idx_event_execution_tenant ON event_execution (tenant_id, message_id, event_handler_name);

-- task_scheduled: PK (tenant_id, workflow_id, task_key)
CREATE TABLE task_scheduled_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    workflow_id TEXT NOT NULL,
    task_key TEXT NOT NULL,
    task_id TEXT NOT NULL,
    created_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    modified_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, workflow_id, task_key)
);
INSERT INTO task_scheduled_tenant (tenant_id, workflow_id, task_key, task_id, created_on, modified_on)
SELECT tenant_id, workflow_id, task_key, task_id, created_on, modified_on FROM task_scheduled;
DROP TABLE task_scheduled;
ALTER TABLE task_scheduled_tenant RENAME TO task_scheduled;

-- task_in_progress: PK (tenant_id, task_def_name, task_id)
CREATE TABLE task_in_progress_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    task_def_name TEXT NOT NULL,
    task_id TEXT NOT NULL,
    workflow_id TEXT NOT NULL,
    in_progress_status INTEGER NOT NULL DEFAULT 0,
    created_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    modified_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, task_def_name, task_id)
);
INSERT INTO task_in_progress_tenant (tenant_id, task_def_name, task_id, workflow_id, in_progress_status, created_on, modified_on)
SELECT tenant_id, task_def_name, task_id, workflow_id, in_progress_status, created_on, modified_on FROM task_in_progress;
DROP TABLE task_in_progress;
ALTER TABLE task_in_progress_tenant RENAME TO task_in_progress;
CREATE INDEX idx_task_in_progress_def ON task_in_progress (tenant_id, task_def_name);

-- workflow_def_to_workflow: PK (tenant_id, workflow_def, date_str, workflow_id)
CREATE TABLE workflow_def_to_workflow_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    workflow_def TEXT NOT NULL,
    date_str TEXT,
    workflow_id TEXT NOT NULL,
    created_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    modified_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, workflow_def, date_str, workflow_id)
);
INSERT INTO workflow_def_to_workflow_tenant (tenant_id, workflow_def, date_str, workflow_id, created_on, modified_on)
SELECT tenant_id, workflow_def, date_str, workflow_id, created_on, modified_on FROM workflow_def_to_workflow;
DROP TABLE workflow_def_to_workflow;
ALTER TABLE workflow_def_to_workflow_tenant RENAME TO workflow_def_to_workflow;
CREATE INDEX idx_workflow_def_to_workflow ON workflow_def_to_workflow (tenant_id, workflow_def, date_str);

-- workflow_pending: PK (tenant_id, workflow_type, workflow_id)
CREATE TABLE workflow_pending_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    workflow_type TEXT NOT NULL,
    workflow_id TEXT NOT NULL,
    created_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    modified_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, workflow_type, workflow_id)
);
INSERT INTO workflow_pending_tenant (tenant_id, workflow_type, workflow_id, created_on, modified_on)
SELECT tenant_id, workflow_type, workflow_id, created_on, modified_on FROM workflow_pending;
DROP TABLE workflow_pending;
ALTER TABLE workflow_pending_tenant RENAME TO workflow_pending;
CREATE INDEX workflow_type_index ON workflow_pending (tenant_id, workflow_type);

-- workflow_to_task: PK (tenant_id, workflow_id, task_id)
CREATE TABLE workflow_to_task_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    workflow_id TEXT NOT NULL,
    task_id TEXT NOT NULL,
    created_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    modified_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, workflow_id, task_id)
);
INSERT INTO workflow_to_task_tenant (tenant_id, workflow_id, task_id, created_on, modified_on)
SELECT tenant_id, workflow_id, task_id, created_on, modified_on FROM workflow_to_task;
DROP TABLE workflow_to_task;
ALTER TABLE workflow_to_task_tenant RENAME TO workflow_to_task;
CREATE INDEX workflow_id_index ON workflow_to_task (tenant_id, workflow_id);

-- skill_metadata: PK (tenant_id, owner_id, name, version)
CREATE TABLE skill_metadata_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    owner_id    VARCHAR(255)  NOT NULL,
    name        VARCHAR(255)  NOT NULL,
    version     VARCHAR(255)  NOT NULL,
    is_latest   BOOLEAN       NOT NULL DEFAULT 0,
    detail_json TEXT          NOT NULL,
    created_at  BIGINT,
    updated_at  BIGINT,
    PRIMARY KEY (tenant_id, owner_id, name, version)
);
INSERT INTO skill_metadata_tenant (tenant_id, owner_id, name, version, is_latest, detail_json, created_at, updated_at)
SELECT 'default', owner_id, name, version, is_latest, detail_json, created_at, updated_at FROM skill_metadata;
DROP TABLE skill_metadata;
ALTER TABLE skill_metadata_tenant RENAME TO skill_metadata;
CREATE INDEX idx_skill_metadata_owner_name ON skill_metadata (tenant_id, owner_id, name);

-- skill_package: PK (tenant_id, handle)
CREATE TABLE skill_package_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    handle     VARCHAR(255) NOT NULL,
    data       TEXT         NOT NULL,
    size_bytes BIGINT,
    created_at BIGINT,
    PRIMARY KEY (tenant_id, handle)
);
INSERT INTO skill_package_tenant (tenant_id, handle, data, size_bytes, created_at)
SELECT 'default', handle, data, size_bytes, created_at FROM skill_package;
DROP TABLE skill_package;
ALTER TABLE skill_package_tenant RENAME TO skill_package;

PRAGMA foreign_keys = ON;
