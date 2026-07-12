-- Tenant isolation: add tenant_id to every tenant-scoped table, backfill existing rows to
-- 'default' (MySQL populates the column DEFAULT for existing rows on ADD COLUMN), and rebuild
-- primary keys / unique keys / indexes so resource identity is unique per tenant.
--
-- No id or queue-name prefixing: uniqueness becomes (tenant_id, <natural key>). The tenant
-- registry table (created in V11) is intentionally NOT touched — it remains global so tenants
-- can be listed irrespective of the active tenant.

-- --------------------------------------------------------------------------------------------------
-- METADATA
-- --------------------------------------------------------------------------------------------------

-- meta_event_handler keeps its surrogate id PK; handler name uniqueness is enforced per-tenant
-- via the index below (matches app-level existence checks).
ALTER TABLE meta_event_handler ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
DROP INDEX event_handler_name_index ON meta_event_handler;
DROP INDEX event_handler_event_index ON meta_event_handler;
CREATE INDEX idx_event_handler_tenant_name ON meta_event_handler (tenant_id, name);
CREATE INDEX idx_event_handler_tenant_event ON meta_event_handler (tenant_id, event);

ALTER TABLE meta_task_def ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE meta_task_def DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, name);

ALTER TABLE meta_workflow_def ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE meta_workflow_def DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, name, version);
DROP INDEX workflow_def_name_index ON meta_workflow_def;
CREATE INDEX workflow_def_name_index ON meta_workflow_def (tenant_id, name);

-- --------------------------------------------------------------------------------------------------
-- EXECUTION
-- --------------------------------------------------------------------------------------------------

-- event_execution's natural key (event_handler_name, event_name, execution_id) is already 3 x
-- varchar(255) = 3060 bytes under utf8mb4, just under InnoDB's 3072-byte index ceiling, so
-- tenant_id cannot join the primary key. Keep the original PK and isolate via a tenant_id column
-- plus a tenant-leading index; every DAO read/write filters by tenant_id. (Matches SQLite.)
ALTER TABLE event_execution ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
CREATE INDEX idx_event_execution_tenant ON event_execution (tenant_id, event_handler_name);

ALTER TABLE poll_data ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE poll_data DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, queue_name, domain);
-- poll_data had an unnamed KEY (queue_name) which MySQL auto-names 'queue_name'; drop then recreate tenant-leading.
DROP INDEX queue_name ON poll_data;
CREATE INDEX idx_poll_data_tenant_queue ON poll_data (tenant_id, queue_name);

ALTER TABLE task_in_progress ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE task_in_progress DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, task_def_name, task_id);

ALTER TABLE task_scheduled ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE task_scheduled DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, workflow_id, task_key);

ALTER TABLE task ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE task DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, task_id);

ALTER TABLE workflow ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, workflow_id);
DROP INDEX workflow_corr_id_index ON workflow;
CREATE INDEX workflow_corr_id_index ON workflow (tenant_id, correlation_id);

ALTER TABLE workflow_def_to_workflow ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow_def_to_workflow DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, workflow_def, date_str, workflow_id);

ALTER TABLE workflow_pending ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow_pending DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, workflow_type, workflow_id);
DROP INDEX workflow_type_index ON workflow_pending;
CREATE INDEX workflow_type_index ON workflow_pending (tenant_id, workflow_type);

ALTER TABLE workflow_to_task ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow_to_task DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, workflow_id, task_id);
DROP INDEX workflow_id_index ON workflow_to_task;
CREATE INDEX workflow_id_index ON workflow_to_task (tenant_id, workflow_id);

-- --------------------------------------------------------------------------------------------------
-- QUEUE
-- --------------------------------------------------------------------------------------------------

ALTER TABLE queue ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE queue DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, queue_name);

ALTER TABLE queue_message ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE queue_message DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, queue_name, message_id);
DROP INDEX combo_queue_message ON queue_message;
CREATE INDEX combo_queue_message ON queue_message (tenant_id, queue_name, priority, popped, deliver_on, created_on);

-- --------------------------------------------------------------------------------------------------
-- FILE STORAGE
-- --------------------------------------------------------------------------------------------------

ALTER TABLE file_metadata ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE file_metadata DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, file_id);
DROP INDEX idx_file_metadata_workflow_id ON file_metadata;
CREATE INDEX idx_file_metadata_workflow_id ON file_metadata (tenant_id, workflow_id);
DROP INDEX idx_file_metadata_task_id ON file_metadata;
CREATE INDEX idx_file_metadata_task_id ON file_metadata (tenant_id, task_id);
DROP INDEX idx_file_metadata_upload_status ON file_metadata;
CREATE INDEX idx_file_metadata_upload_status ON file_metadata (tenant_id, upload_status);

-- --------------------------------------------------------------------------------------------------
-- AGENTSPAN SKILLS
-- --------------------------------------------------------------------------------------------------

-- skill_metadata's natural key (owner_id, name, version) is 3 x varchar(255) = 3060 bytes under
-- utf8mb4, just under InnoDB's 3072-byte index ceiling, so tenant_id cannot join the primary key.
-- Keep the original PK and isolate via a tenant_id column plus a tenant-leading index; every DAO
-- read/write filters by tenant_id. (Same approach as event_execution.)
ALTER TABLE skill_metadata ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
CREATE INDEX idx_skill_metadata_tenant_owner ON skill_metadata (tenant_id, owner_id);

ALTER TABLE skill_package ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE skill_package DROP PRIMARY KEY, ADD PRIMARY KEY (tenant_id, handle);
