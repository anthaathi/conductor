-- Tenant isolation: add tenant_id to every tenant-scoped table.
-- Existing rows are backfilled to 'default' via the column DEFAULT.
-- Primary keys and unique constraints are rebuilt as tenant-composite so
-- resource identity is unique per tenant rather than globally.

-- =================================================================================
-- METADATA DAO TABLES
-- =================================================================================

-- meta_event_handler keeps its SERIAL id PK; add tenant_id + unique(name) per tenant.
ALTER TABLE meta_event_handler ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
DROP INDEX IF EXISTS event_handler_name_index;
DROP INDEX IF EXISTS event_handler_event_index;
CREATE INDEX event_handler_name_index ON meta_event_handler (tenant_id, name);
CREATE INDEX event_handler_event_index ON meta_event_handler (tenant_id, event);
CREATE UNIQUE INDEX unique_tenant_event_handler_name ON meta_event_handler (tenant_id, name);

-- meta_task_def: PK (name) -> (tenant_id, name)
ALTER TABLE meta_task_def ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE meta_task_def DROP CONSTRAINT meta_task_def_pkey;
ALTER TABLE meta_task_def ADD PRIMARY KEY (tenant_id, name);

-- meta_workflow_def: PK (name, version) -> (tenant_id, name, version)
ALTER TABLE meta_workflow_def ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE meta_workflow_def DROP CONSTRAINT meta_workflow_def_pkey;
ALTER TABLE meta_workflow_def ADD PRIMARY KEY (tenant_id, name, version);
DROP INDEX IF EXISTS workflow_def_name_index;
CREATE INDEX workflow_def_name_index ON meta_workflow_def (tenant_id, name);

-- =================================================================================
-- EXECUTION DAO TABLES
-- =================================================================================

-- event_execution: PK (event_handler_name, event_name, execution_id) -> (+ tenant_id)
ALTER TABLE event_execution ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE event_execution DROP CONSTRAINT event_execution_pkey;
ALTER TABLE event_execution ADD PRIMARY KEY (tenant_id, event_handler_name, event_name, execution_id);

-- poll_data: PK (queue_name, domain) -> (tenant_id, queue_name, domain)
ALTER TABLE poll_data ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE poll_data DROP CONSTRAINT poll_data_pkey;
ALTER TABLE poll_data ADD PRIMARY KEY (tenant_id, queue_name, domain);
DROP INDEX IF EXISTS poll_data_queue_name_idx;
CREATE INDEX poll_data_queue_name_idx ON poll_data (tenant_id, queue_name);

-- task_scheduled: PK (workflow_id, task_key) -> (tenant_id, workflow_id, task_key)
ALTER TABLE task_scheduled ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE task_scheduled DROP CONSTRAINT task_scheduled_pkey;
ALTER TABLE task_scheduled ADD PRIMARY KEY (tenant_id, workflow_id, task_key);

-- task_in_progress: PK (task_def_name, task_id) -> (tenant_id, task_def_name, task_id)
ALTER TABLE task_in_progress ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE task_in_progress DROP CONSTRAINT task_in_progress_pkey;
ALTER TABLE task_in_progress ADD PRIMARY KEY (tenant_id, task_def_name, task_id);

-- task: PK (task_id) -> (tenant_id, task_id)
ALTER TABLE task ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE task DROP CONSTRAINT task_pkey;
ALTER TABLE task ADD PRIMARY KEY (tenant_id, task_id);

-- workflow: PK (workflow_id) -> (tenant_id, workflow_id)
ALTER TABLE workflow ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow DROP CONSTRAINT workflow_pkey;
ALTER TABLE workflow ADD PRIMARY KEY (tenant_id, workflow_id);

-- workflow_def_to_workflow: PK (workflow_def, date_str, workflow_id) -> (+ tenant_id)
ALTER TABLE workflow_def_to_workflow ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow_def_to_workflow DROP CONSTRAINT workflow_def_to_workflow_pkey;
ALTER TABLE workflow_def_to_workflow ADD PRIMARY KEY (tenant_id, workflow_def, date_str, workflow_id);

-- workflow_pending: PK (workflow_type, workflow_id) -> (tenant_id, workflow_type, workflow_id)
ALTER TABLE workflow_pending ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow_pending DROP CONSTRAINT workflow_pending_pkey;
ALTER TABLE workflow_pending ADD PRIMARY KEY (tenant_id, workflow_type, workflow_id);
DROP INDEX IF EXISTS workflow_type_index;
CREATE INDEX workflow_type_index ON workflow_pending (tenant_id, workflow_type);

-- workflow_to_task: PK (workflow_id, task_id) -> (tenant_id, workflow_id, task_id)
ALTER TABLE workflow_to_task ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow_to_task DROP CONSTRAINT workflow_to_task_pkey;
ALTER TABLE workflow_to_task ADD PRIMARY KEY (tenant_id, workflow_id, task_id);
DROP INDEX IF EXISTS workflow_id_index;
CREATE INDEX workflow_id_index ON workflow_to_task (tenant_id, workflow_id);

-- =================================================================================
-- QUEUE DAO TABLES
-- =================================================================================

-- queue: PK (queue_name) -> (tenant_id, queue_name)
ALTER TABLE queue ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE queue DROP CONSTRAINT queue_pkey;
ALTER TABLE queue ADD PRIMARY KEY (tenant_id, queue_name);

-- queue_message: PK (queue_name, message_id) -> (tenant_id, queue_name, message_id)
ALTER TABLE queue_message ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE queue_message DROP CONSTRAINT queue_message_pkey;
ALTER TABLE queue_message ADD PRIMARY KEY (tenant_id, queue_name, message_id);
-- Rebuild the combo index tenant-leading for tenant-scoped pops; keep a queue-leading
-- variant for internal cross-tenant decider polling.
DROP INDEX IF EXISTS combo_queue_message;
CREATE INDEX combo_queue_message ON queue_message USING btree (queue_name, priority desc, popped, deliver_on, created_on);
CREATE INDEX combo_queue_message_tenant ON queue_message USING btree (tenant_id, queue_name, priority desc, popped, deliver_on, created_on);

-- =================================================================================
-- INDEX DAO TABLES
-- =================================================================================

-- workflow_index: PK (workflow_id) -> (tenant_id, workflow_id)
ALTER TABLE workflow_index ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE workflow_index DROP CONSTRAINT workflow_index_pkey;
ALTER TABLE workflow_index ADD PRIMARY KEY (tenant_id, workflow_id);
DROP INDEX IF EXISTS workflow_index_correlation_id_idx;
CREATE INDEX workflow_index_correlation_id_idx ON workflow_index (tenant_id, correlation_id);
DROP INDEX IF EXISTS workflow_index_workflow_type_idx;
CREATE INDEX workflow_index_workflow_type_idx ON workflow_index (tenant_id, workflow_type);
DROP INDEX IF EXISTS workflow_index_start_time_idx;
CREATE INDEX workflow_index_start_time_idx ON workflow_index (tenant_id, start_time);
DROP INDEX IF EXISTS workflow_index_status_idx;
CREATE INDEX workflow_index_status_idx ON workflow_index (tenant_id, status);

-- task_index: PK (task_id) -> (tenant_id, task_id)
ALTER TABLE task_index ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE task_index DROP CONSTRAINT task_index_pkey;
ALTER TABLE task_index ADD PRIMARY KEY (tenant_id, task_id);
DROP INDEX IF EXISTS task_index_task_id_idx;
CREATE INDEX task_index_task_id_idx ON task_index (tenant_id, task_id);
DROP INDEX IF EXISTS task_index_task_type_idx;
CREATE INDEX task_index_task_type_idx ON task_index (tenant_id, task_type);
DROP INDEX IF EXISTS task_index_task_def_name_idx;
CREATE INDEX task_index_task_def_name_idx ON task_index (tenant_id, task_def_name);
DROP INDEX IF EXISTS task_index_status_idx;
CREATE INDEX task_index_status_idx ON task_index (tenant_id, status);
DROP INDEX IF EXISTS task_index_update_time_idx;
CREATE INDEX task_index_update_time_idx ON task_index (tenant_id, update_time);
DROP INDEX IF EXISTS task_index_workflow_type_idx;
CREATE INDEX task_index_workflow_type_idx ON task_index (tenant_id, workflow_type);

-- task_execution_logs: keep SERIAL log_id PK; add tenant_id column + tenant-leading index
ALTER TABLE task_execution_logs ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
DROP INDEX IF EXISTS task_execution_logs_task_id_idx;
CREATE INDEX task_execution_logs_task_id_idx ON task_execution_logs (tenant_id, task_id);

-- =================================================================================
-- FILE METADATA TABLE
-- =================================================================================

-- file_metadata: PK (file_id) -> (tenant_id, file_id)
ALTER TABLE file_metadata ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE file_metadata DROP CONSTRAINT file_metadata_pkey;
ALTER TABLE file_metadata ADD PRIMARY KEY (tenant_id, file_id);
DROP INDEX IF EXISTS idx_file_metadata_workflow_id;
CREATE INDEX idx_file_metadata_workflow_id ON file_metadata (tenant_id, workflow_id);
DROP INDEX IF EXISTS idx_file_metadata_task_id;
CREATE INDEX idx_file_metadata_task_id ON file_metadata (tenant_id, task_id);
DROP INDEX IF EXISTS idx_file_metadata_upload_status;
CREATE INDEX idx_file_metadata_upload_status ON file_metadata (tenant_id, upload_status);

-- =================================================================================
-- SKILL TABLES (AgentSpan)
-- =================================================================================

-- skill_metadata: PK (owner_id, name, version) -> (tenant_id, owner_id, name, version)
ALTER TABLE skill_metadata ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE skill_metadata DROP CONSTRAINT skill_metadata_pkey;
ALTER TABLE skill_metadata ADD PRIMARY KEY (tenant_id, owner_id, name, version);
DROP INDEX IF EXISTS idx_skill_metadata_owner_name;
CREATE INDEX idx_skill_metadata_owner_name ON skill_metadata (tenant_id, owner_id, name);

-- skill_package: PK (handle) -> (tenant_id, handle)
ALTER TABLE skill_package ADD COLUMN tenant_id VARCHAR(128) NOT NULL DEFAULT 'default';
ALTER TABLE skill_package DROP CONSTRAINT skill_package_pkey;
ALTER TABLE skill_package ADD PRIMARY KEY (tenant_id, handle);
