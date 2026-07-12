CREATE TABLE poll_data_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    queue_name TEXT NOT NULL,
    domain TEXT NOT NULL,
    json_data TEXT NOT NULL,
    created_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    modified_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, queue_name, domain)
);
INSERT INTO poll_data_tenant
SELECT tenant_id, queue_name, domain, json_data, created_on, modified_on FROM poll_data;
DROP TABLE poll_data;
ALTER TABLE poll_data_tenant RENAME TO poll_data;
CREATE INDEX poll_data_queue_name_idx ON poll_data(tenant_id, queue_name);
