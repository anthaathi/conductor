CREATE TABLE schema_definitions (
    tenant_id VARCHAR(128) NOT NULL,
    name VARCHAR(255) NOT NULL,
    version INTEGER NOT NULL,
    type VARCHAR(32) NOT NULL,
    json_data TEXT NOT NULL,
    created_on TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    modified_on TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, name, version)
);

CREATE INDEX idx_schema_definitions_name ON schema_definitions (tenant_id, name);
