CREATE TABLE file_metadata_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    file_id VARCHAR(255) NOT NULL,
    file_name VARCHAR(1024) NOT NULL,
    content_type VARCHAR(255) NOT NULL,
    storage_content_hash VARCHAR(255),
    storage_content_size BIGINT,
    storage_type VARCHAR(50) NOT NULL,
    storage_path VARCHAR(2048) NOT NULL,
    upload_status VARCHAR(50) NOT NULL DEFAULT 'UPLOADING',
    workflow_id VARCHAR(255) NOT NULL,
    task_id VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, file_id)
);
INSERT INTO file_metadata_tenant
SELECT 'default', file_id, file_name, content_type, storage_content_hash,
       storage_content_size, storage_type, storage_path, upload_status,
       workflow_id, task_id, created_at, updated_at
FROM file_metadata;
DROP TABLE file_metadata;
ALTER TABLE file_metadata_tenant RENAME TO file_metadata;
CREATE INDEX idx_file_metadata_workflow_id ON file_metadata (tenant_id, workflow_id);
CREATE INDEX idx_file_metadata_task_id ON file_metadata (tenant_id, task_id);
CREATE INDEX idx_file_metadata_upload_status ON file_metadata (tenant_id, upload_status);
