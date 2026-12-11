ALTER TABLE outbox_events
    ADD COLUMN attempt_count INTEGER NOT NULL DEFAULT 0;

ALTER TABLE card_transactions
    ADD CONSTRAINT uk_card_transactions_request_id UNIQUE (request_id);

ALTER TABLE card_transactions
    ADD CONSTRAINT uk_card_transactions_original_transaction_id UNIQUE (original_transaction_id);

ALTER TABLE card_limits
    ADD CONSTRAINT uk_card_limits_card_id UNIQUE (card_id);
