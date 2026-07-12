CREATE TABLE scheduler_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    scheduler_name VARCHAR(255) NOT NULL,
    workflow_name VARCHAR(255) NOT NULL,
    json_data TEXT NOT NULL,
    next_run_time BIGINT,
    PRIMARY KEY (tenant_id, scheduler_name)
);
INSERT INTO scheduler_tenant SELECT 'default', scheduler_name, workflow_name, json_data, next_run_time FROM scheduler;
DROP TABLE scheduler;
ALTER TABLE scheduler_tenant RENAME TO scheduler;
CREATE INDEX scheduler_workflow_name_idx ON scheduler (tenant_id, workflow_name);
CREATE INDEX scheduler_next_run_time_idx ON scheduler (tenant_id, next_run_time);

CREATE TABLE scheduler_execution_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    execution_id VARCHAR(255) NOT NULL,
    schedule_name VARCHAR(255) NOT NULL,
    state VARCHAR(50) NOT NULL,
    json_data TEXT NOT NULL,
    PRIMARY KEY (tenant_id, execution_id)
);
INSERT INTO scheduler_execution_tenant SELECT 'default', execution_id, schedule_name, state, json_data FROM scheduler_execution;
DROP TABLE scheduler_execution;
ALTER TABLE scheduler_execution_tenant RENAME TO scheduler_execution;
CREATE INDEX scheduler_execution_schedule_name_idx ON scheduler_execution (tenant_id, schedule_name);
CREATE INDEX scheduler_execution_state_idx ON scheduler_execution (tenant_id, state);

CREATE TABLE workflow_scheduled_executions_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    execution_id VARCHAR(255) NOT NULL,
    schedule_name VARCHAR(255) NOT NULL,
    workflow_name VARCHAR(255),
    workflow_id VARCHAR(255),
    reason VARCHAR(1024),
    stack_trace TEXT,
    state VARCHAR(50) NOT NULL,
    scheduled_time BIGINT NOT NULL,
    execution_time BIGINT,
    start_workflow_request TEXT,
    PRIMARY KEY (tenant_id, execution_id)
);
INSERT INTO workflow_scheduled_executions_tenant
SELECT 'default', execution_id, schedule_name, workflow_name, workflow_id, reason,
       stack_trace, state, scheduled_time, execution_time, start_workflow_request
FROM workflow_scheduled_executions;
DROP TABLE workflow_scheduled_executions;
ALTER TABLE workflow_scheduled_executions_tenant RENAME TO workflow_scheduled_executions;
CREATE INDEX workflow_scheduled_executions_schedule_name_idx
ON workflow_scheduled_executions (tenant_id, schedule_name);
CREATE INDEX workflow_scheduled_executions_execution_time_idx
ON workflow_scheduled_executions (tenant_id, execution_time);

CREATE TABLE scheduler_next_run_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    key TEXT NOT NULL,
    epoch_millis INTEGER NOT NULL,
    PRIMARY KEY (tenant_id, key)
);
INSERT INTO scheduler_next_run_tenant SELECT 'default', key, epoch_millis FROM scheduler_next_run;
DROP TABLE scheduler_next_run;
ALTER TABLE scheduler_next_run_tenant RENAME TO scheduler_next_run;
