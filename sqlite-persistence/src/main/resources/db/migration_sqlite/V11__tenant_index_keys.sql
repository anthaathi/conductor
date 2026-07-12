CREATE TABLE workflow_index_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    workflow_id TEXT NOT NULL,
    correlation_id TEXT,
    workflow_type TEXT NOT NULL,
    start_time DATETIME NOT NULL,
    status TEXT NOT NULL,
    json_data TEXT NOT NULL,
    update_time DATETIME NOT NULL DEFAULT '1970-01-01 00:00:00',
    parent_workflow_id TEXT NOT NULL DEFAULT '',
    classifier TEXT,
    PRIMARY KEY (tenant_id, workflow_id)
);
INSERT INTO workflow_index_tenant
SELECT tenant_id, workflow_id, correlation_id, workflow_type, start_time, status,
       json_data, update_time, parent_workflow_id, classifier FROM workflow_index;
DROP TABLE workflow_index;
ALTER TABLE workflow_index_tenant RENAME TO workflow_index;
CREATE INDEX workflow_index_correlation_id_idx ON workflow_index(tenant_id, correlation_id);
CREATE INDEX workflow_index_start_time_idx ON workflow_index(tenant_id, start_time);
CREATE INDEX workflow_index_status_idx ON workflow_index(tenant_id, status);
CREATE INDEX workflow_index_workflow_type_idx ON workflow_index(tenant_id, workflow_type);
CREATE INDEX workflow_index_parent_workflow_id_idx ON workflow_index(tenant_id, parent_workflow_id);
CREATE INDEX workflow_index_classifier_idx ON workflow_index(tenant_id, classifier, start_time);

CREATE TABLE task_index_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    task_id TEXT NOT NULL,
    task_type TEXT NOT NULL,
    task_def_name TEXT NOT NULL,
    status TEXT NOT NULL,
    start_time DATETIME NOT NULL,
    update_time DATETIME NOT NULL,
    workflow_type TEXT NOT NULL,
    json_data TEXT NOT NULL,
    PRIMARY KEY (tenant_id, task_id)
);
INSERT INTO task_index_tenant
SELECT tenant_id, task_id, task_type, task_def_name, status, start_time,
       update_time, workflow_type, json_data FROM task_index;
DROP TABLE task_index;
ALTER TABLE task_index_tenant RENAME TO task_index;
CREATE INDEX task_index_status_idx ON task_index(tenant_id, status);
CREATE INDEX task_index_task_def_name_idx ON task_index(tenant_id, task_def_name);
CREATE INDEX task_index_task_id_idx ON task_index(tenant_id, task_id);
CREATE INDEX task_index_task_type_idx ON task_index(tenant_id, task_type);
CREATE INDEX task_index_update_time_idx ON task_index(tenant_id, update_time);
CREATE INDEX task_index_workflow_type_idx ON task_index(tenant_id, workflow_type);
DROP INDEX task_execution_logs_task_id_idx;
CREATE INDEX task_execution_logs_task_id_idx
ON task_execution_logs(tenant_id, task_id, created_time);
