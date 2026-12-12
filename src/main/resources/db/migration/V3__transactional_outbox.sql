CREATE TABLE outbox_events (
  id varchar(36) PRIMARY KEY,
  aggregate_id varchar(36) NOT NULL REFERENCES transfers(id),
  event_type varchar(120) NOT NULL,
  payload jsonb NOT NULL,
  status varchar(16) NOT NULL CHECK (status IN ('PENDING', 'PUBLISHED', 'DEAD')),
  attempts integer NOT NULL DEFAULT 0 CHECK (attempts >= 0),
  occurred_at timestamptz NOT NULL,
  next_attempt_at timestamptz NOT NULL,
  published_at timestamptz,
  last_error varchar(500)
);
CREATE INDEX outbox_pending_idx ON outbox_events(status, next_attempt_at, occurred_at);

CREATE TABLE processed_events (
  event_id varchar(36) PRIMARY KEY,
  event_type varchar(120) NOT NULL,
  processed_at timestamptz NOT NULL
);
