CREATE TABLE form_definitions (
  tenant_id VARCHAR(255) NOT NULL,
  id VARCHAR(255) NOT NULL,
  version INTEGER NOT NULL,
  json_data TEXT NOT NULL,
  created_on TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  modified_on TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (tenant_id, id, version)
);
