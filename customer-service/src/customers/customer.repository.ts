import type { Pool } from "pg";
import type { CreateCustomerBody, Customer, CustomerId } from "./customer.contract.js";

export interface CustomerRepository {
  insert(customer: CreateCustomerBody): Promise<Customer | undefined>;
  findById(id: CustomerId): Promise<Customer | undefined>;
}

export function createCustomerRepository(database: Pool): CustomerRepository {
  return {
    async insert({ name, email }) {
      const result = await database.query<Customer>(
        `INSERT INTO customers (name, email)
         VALUES ($1, lower($2))
         ON CONFLICT (lower(email)) DO NOTHING
         RETURNING id, name, email`,
        [name, email],
      );
      return result.rows[0];
    },

    async findById(id) {
      const result = await database.query<Customer>(
        "SELECT id, name, email FROM customers WHERE id = $1",
        [id],
      );
      return result.rows[0];
    },
  };
}
