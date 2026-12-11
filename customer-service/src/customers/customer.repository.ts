import type { Pool } from "pg";
import type { CreateCustomerBody, Customer, CustomerId } from "./customer.contract.js";

type PendingCustomer = Customer & { accountId: string };

export interface CustomerRepository {
  reserve(customer: CreateCustomerBody): Promise<PendingCustomer | undefined>;
  complete(id: CustomerId): Promise<Customer | undefined>;
  findById(id: CustomerId): Promise<Customer | undefined>;
  findAll(): Promise<Customer[]>;
}

export function createCustomerRepository(database: Pool): CustomerRepository {
  return {
    async reserve({ name, email, initialAccountType }) {
      const result = await database.query<PendingCustomer>(
        `INSERT INTO customers (name, email, initial_account_type)
         VALUES ($1, lower($2), $3)
         ON CONFLICT (lower(email)) DO UPDATE
         SET initial_account_type = EXCLUDED.initial_account_type
         WHERE NOT customers.provisioned
           AND customers.name = EXCLUDED.name
           AND (customers.initial_account_type IS NULL
                OR customers.initial_account_type = EXCLUDED.initial_account_type)
         RETURNING id, name, email, initial_account_id AS "accountId"`,
        [name, email, initialAccountType],
      );
      return result.rows[0];
    },

    async complete(id) {
      const result = await database.query<Customer>(
        `UPDATE customers SET provisioned = true
         WHERE id = $1 AND NOT provisioned RETURNING id, name, email`,
        [id],
      );
      return result.rows[0];
    },

    async findById(id) {
      const result = await database.query<Customer>(
        "SELECT id, name, email FROM customers WHERE id = $1 AND provisioned",
        [id],
      );
      return result.rows[0];
    },

    async findAll() {
      const result = await database.query<Customer>(
        "SELECT id, name, email FROM customers WHERE provisioned ORDER BY id ASC",
      );
      return result.rows;
    },
  };
}
