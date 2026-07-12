PRAGMA foreign_keys = OFF;

ALTER TABLE meta_event_handler ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';

CREATE TABLE meta_workflow_def_tenant (
    created_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    modified_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    name TEXT NOT NULL,
    version INTEGER NOT NULL,
    latest_version INTEGER DEFAULT 0 NOT NULL,
    json_data TEXT NOT NULL,
    PRIMARY KEY (tenant_id, name, version)
);
INSERT INTO meta_workflow_def_tenant SELECT created_on, modified_on, 'default', name, version, latest_version, json_data FROM meta_workflow_def;
DROP TABLE meta_workflow_def;
ALTER TABLE meta_workflow_def_tenant RENAME TO meta_workflow_def;
CREATE INDEX workflow_def_name_index ON meta_workflow_def(tenant_id, name);

CREATE TABLE meta_task_def_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    name TEXT NOT NULL,
    json_data TEXT NOT NULL,
    created_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    modified_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, name)
);
INSERT INTO meta_task_def_tenant SELECT 'default', name, json_data, created_on, modified_on FROM meta_task_def;
DROP TABLE meta_task_def;
ALTER TABLE meta_task_def_tenant RENAME TO meta_task_def;

ALTER TABLE event_execution ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE poll_data ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE task_scheduled ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE task_in_progress ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE task ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow_def_to_workflow ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow_pending ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow_to_task ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE queue ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE queue_message ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE task_execution_logs ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE task_index ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow_index ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';

CREATE INDEX idx_event_handler_tenant_name ON meta_event_handler(tenant_id, name);
CREATE INDEX idx_poll_data_tenant_queue ON poll_data(tenant_id, queue_name);
CREATE INDEX idx_task_tenant_id ON task(tenant_id, task_id);
CREATE INDEX idx_workflow_tenant_id ON workflow(tenant_id, workflow_id);
CREATE INDEX idx_queue_tenant_name ON queue(tenant_id, queue_name);
CREATE INDEX idx_queue_message_tenant ON queue_message(tenant_id, queue_name, message_id);
CREATE INDEX idx_task_index_tenant ON task_index(tenant_id, task_id);
CREATE INDEX idx_workflow_index_tenant ON workflow_index(tenant_id, workflow_id);

PRAGMA foreign_keys = ON;
