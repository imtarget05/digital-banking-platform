ALTER TABLE transfers ADD COLUMN caller_subject varchar(255);

-- Existing transfers predate caller scoping. Preserve replay behavior for their original source owner.
UPDATE transfers t SET caller_subject = a.customer_id
FROM accounts a WHERE a.id = t.source_account_id;

ALTER TABLE transfers ALTER COLUMN caller_subject SET NOT NULL;
DO $$
DECLARE constraint_name text;
BEGIN
  SELECT c.conname INTO constraint_name
  FROM pg_constraint c
  JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = ANY(c.conkey)
  WHERE c.conrelid = 'transfers'::regclass AND c.contype = 'u'
    AND a.attname = 'idempotency_key';
  IF constraint_name IS NOT NULL THEN
    EXECUTE format('ALTER TABLE transfers DROP CONSTRAINT %I', constraint_name);
  END IF;
END $$;
ALTER TABLE transfers ADD CONSTRAINT transfers_caller_idempotency_key UNIQUE (caller_subject, idempotency_key);
