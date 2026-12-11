-- Up Migration
ALTER TABLE customers
    ADD COLUMN provisioned boolean NOT NULL DEFAULT false,
    ADD COLUMN initial_account_type varchar(20),
    ADD COLUMN initial_account_id uuid NOT NULL DEFAULT gen_random_uuid();

-- Down Migration
ALTER TABLE customers
    DROP COLUMN initial_account_id,
    DROP COLUMN initial_account_type,
    DROP COLUMN provisioned;
