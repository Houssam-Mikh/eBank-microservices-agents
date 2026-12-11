-- Up Migration
CREATE TABLE customers (
    id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name varchar(120) NOT NULL,
    email varchar(254) NOT NULL
);

CREATE UNIQUE INDEX customers_email_lower_idx ON customers (lower(email));

-- Down Migration
DROP TABLE customers;
