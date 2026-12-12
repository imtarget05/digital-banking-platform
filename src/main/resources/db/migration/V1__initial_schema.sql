CREATE TABLE accounts (
  id varchar(36) PRIMARY KEY,
  customer_id varchar(255) NOT NULL UNIQUE,
  balance numeric(19,2) NOT NULL CHECK (balance >= 0),
  currency varchar(3) NOT NULL
);
CREATE TABLE transfers (
  id varchar(36) PRIMARY KEY,
  idempotency_key varchar(120) NOT NULL UNIQUE,
  source_account_id varchar(36) NOT NULL REFERENCES accounts(id),
  destination_account_id varchar(36) NOT NULL REFERENCES accounts(id),
  amount numeric(19,2) NOT NULL CHECK (amount > 0),
  currency varchar(3) NOT NULL,
  created_at timestamptz NOT NULL
);
CREATE TABLE ledger_entries (
  id varchar(36) PRIMARY KEY,
  transfer_id varchar(36) NOT NULL REFERENCES transfers(id),
  account_id varchar(36) NOT NULL REFERENCES accounts(id),
  amount numeric(19,2) NOT NULL CHECK (amount <> 0),
  created_at timestamptz NOT NULL
);
CREATE INDEX ledger_transfer_idx ON ledger_entries(transfer_id);
