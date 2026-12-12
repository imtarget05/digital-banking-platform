CREATE TABLE audit_logs (
  id varchar(36) PRIMARY KEY,
  actor_subject varchar(255) NOT NULL,
  action varchar(80) NOT NULL,
  resource_type varchar(80) NOT NULL,
  resource_id varchar(36) NOT NULL,
  occurred_at timestamptz NOT NULL,
  details varchar(500)
);
CREATE INDEX audit_actor_time_idx ON audit_logs(actor_subject, occurred_at DESC);
