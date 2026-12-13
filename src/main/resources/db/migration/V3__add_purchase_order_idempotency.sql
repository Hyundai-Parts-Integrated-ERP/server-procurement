ALTER TABLE purchase_orders
    ADD COLUMN idempotency_key VARCHAR(100),
    ADD COLUMN request_hash    VARCHAR(64);

UPDATE purchase_orders
SET idempotency_key = 'seed:' || po_number,
    request_hash    = encode(sha256(('seed:' || po_number)::bytea), 'hex');

ALTER TABLE purchase_orders
    ALTER COLUMN idempotency_key SET NOT NULL,
    ALTER COLUMN request_hash    SET NOT NULL,
    ADD CONSTRAINT uk_purchase_orders_idempotency_key UNIQUE (idempotency_key);