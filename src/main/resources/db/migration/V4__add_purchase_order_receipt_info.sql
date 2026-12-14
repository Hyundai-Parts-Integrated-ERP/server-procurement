ALTER TABLE purchase_orders
    ADD COLUMN received_date DATE,
    ADD COLUMN receive_note  VARCHAR(500);

UPDATE purchase_orders
SET received_date = (received_at AT TIME ZONE 'Asia/Seoul')::date
WHERE received_at IS NOT NULL;