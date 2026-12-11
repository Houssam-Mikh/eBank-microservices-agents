CREATE UNIQUE INDEX IF NOT EXISTS account_open_customer_type_idx
    ON account (customer_id, type)
    WHERE closed_at IS NULL;
