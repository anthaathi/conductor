-- Tenant isolation for scheduler tables: add tenant_id, backfill existing rows to 'default'
-- (MySQL populates the column DEFAULT for existing rows on ADD COLUMN), and rebuild primary
-- keys and indexes so schedule identity is unique per tenant. No id/name prefixing.

ALTER TABLE scheduler ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE scheduler DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, scheduler_name);
DROP INDEX scheduler_workflow_name_idx ON scheduler;
CREATE INDEX scheduler_workflow_name_idx ON scheduler (tenant_id, workflow_name);
DROP INDEX scheduler_next_run_time_idx ON scheduler;
CREATE INDEX scheduler_next_run_time_idx ON scheduler (tenant_id, next_run_time);

ALTER TABLE scheduler_execution ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE scheduler_execution DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, execution_id);
DROP INDEX scheduler_execution_schedule_name_idx ON scheduler_execution;
CREATE INDEX scheduler_execution_schedule_name_idx ON scheduler_execution (tenant_id, schedule_name);
DROP INDEX scheduler_execution_state_idx ON scheduler_execution;
CREATE INDEX scheduler_execution_state_idx ON scheduler_execution (tenant_id, state);

ALTER TABLE workflow_scheduled_executions ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow_scheduled_executions DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, execution_id);
DROP INDEX workflow_scheduled_executions_schedule_name_idx ON workflow_scheduled_executions;
CREATE INDEX workflow_scheduled_executions_schedule_name_idx ON workflow_scheduled_executions (tenant_id, schedule_name);
DROP INDEX workflow_scheduled_executions_execution_time_idx ON workflow_scheduled_executions;
CREATE INDEX workflow_scheduled_executions_execution_time_idx ON workflow_scheduled_executions (tenant_id, execution_time);

-- scheduler_next_run is a key-value store keyed by schedule name or a multi-cron JSON payload.
-- Without tenant_id in the PK, the same schedule name in two tenants would collide on the key.
ALTER TABLE scheduler_next_run ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE scheduler_next_run DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, `key`);
