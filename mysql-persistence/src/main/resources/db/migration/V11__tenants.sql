CREATE TABLE tenants (
    tenant_id VARCHAR(128) NOT NULL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    created_on TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    modified_on TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE INDEX idx_tenants_name ON tenants (name);

INSERT IGNORE INTO tenants (tenant_id, name) VALUES ('default', 'Default');
