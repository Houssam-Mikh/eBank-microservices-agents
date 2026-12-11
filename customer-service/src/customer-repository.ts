import type { Pool } from "pg";
import type { CreateCustomerBody, Customer, CustomerId } from "./contract.js";

export async function insertCustomer(
  database: Pool,
  { name, email }: CreateCustomerBody,
): Promise<Customer | undefined> {
  const result = await database.query<Customer>(
    `INSERT INTO customers (name, email)
     VALUES ($1, lower($2))
     ON CONFLICT (lower(email)) DO NOTHING
     RETURNING id, name, email`,
    [name, email],
  );
  return result.rows[0];
}

export async function findCustomer(database: Pool, id: CustomerId): Promise<Customer | undefined> {
  const result = await database.query<Customer>(
    "SELECT id, name, email FROM customers WHERE id = $1",
    [id],
  );
  return result.rows[0];
}
