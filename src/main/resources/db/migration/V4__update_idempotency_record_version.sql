-- Set version to 0 for any records with null version to satisfy Hibernate versioning requirements
UPDATE idempotency_record SET version = 0 WHERE version IS NULL;

-- Make version NOT NULL again as it should be for optimistic locking
ALTER TABLE idempotency_record
    ALTER COLUMN version SET NOT NULL;

