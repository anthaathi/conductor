PRAGMA foreign_keys = OFF;

CREATE TABLE queue_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    queue_name TEXT NOT NULL,
    created_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, queue_name)
);
INSERT INTO queue_tenant (tenant_id, queue_name, created_on)
SELECT tenant_id, queue_name, created_on FROM queue;
DROP TABLE queue;
ALTER TABLE queue_tenant RENAME TO queue;

CREATE TABLE queue_message_tenant (
    tenant_id VARCHAR(128) NOT NULL DEFAULT 'default',
    queue_name TEXT NOT NULL,
    message_id TEXT NOT NULL,
    deliver_on DATETIME DEFAULT CURRENT_TIMESTAMP,
    priority INTEGER DEFAULT 0,
    popped INTEGER DEFAULT 0,
    offset_time_seconds INTEGER,
    payload TEXT,
    created_on DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, queue_name, message_id)
);
INSERT INTO queue_message_tenant (
    tenant_id, queue_name, message_id, deliver_on, priority, popped,
    offset_time_seconds, payload, created_on)
SELECT tenant_id, queue_name, message_id, deliver_on, priority, popped,
       offset_time_seconds, payload, created_on
FROM queue_message;
DROP TABLE queue_message;
ALTER TABLE queue_message_tenant RENAME TO queue_message;
CREATE INDEX idx_queue_message_combo
ON queue_message (tenant_id, queue_name, priority DESC, popped, deliver_on, created_on);

PRAGMA foreign_keys = ON;
