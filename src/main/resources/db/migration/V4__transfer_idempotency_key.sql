ALTER TABLE _transfer
ADD COLUMN idempotency_key UUID;

ALTER TABLE _transfer
ADD CONSTRAINT uq_transfer_from_wallet_idempotency_key
UNIQUE (from_wallet, idempotency_key);