ALTER TABLE outbox_events ADD COLUMN lease_owner varchar(36);
ALTER TABLE outbox_events ADD COLUMN lease_until timestamptz;

-- Recover any in-flight rows from a worker that was stopped during deployment.
UPDATE outbox_events SET status='PENDING' WHERE status='PUBLISHING';
ALTER TABLE outbox_events DROP CONSTRAINT IF EXISTS outbox_events_status_check;
ALTER TABLE outbox_events ADD CONSTRAINT outbox_events_status_check
  CHECK (status IN ('PENDING', 'PUBLISHING', 'PUBLISHED', 'DEAD'));
CREATE INDEX outbox_lease_idx ON outbox_events(status, lease_until) WHERE status='PUBLISHING';
