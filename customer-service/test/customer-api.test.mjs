import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { test } from "node:test";
import { Pool } from "pg";
import { createApp } from "../dist/app.js";

const connectionString = process.env.CUSTOMER_TEST_DB_URL;
assert.ok(connectionString, "Set CUSTOMER_TEST_DB_URL to a migrated test database.");

function openTestApp(t) {
  const database = new Pool({ connectionString, connectionTimeoutMillis: 5_000 });
  const app = createApp(database);
  app.addHook("onClose", async () => database.end());
  t.after(() => app.close());
  return app;
}

test("POST creates a normalized customer that a new app instance can retrieve", async (t) => {
  const app = openTestApp(t);
  const email = `${randomUUID()}@example.test`;
  const response = await app.inject({
    method: "POST",
    url: "/customers",
    payload: { name: "  Amal Example  ", email: email.toUpperCase() },
  });
  assert.equal(response.statusCode, 201);
  const { id } = response.json();
  assert.ok(Number.isInteger(id) && id > 0);
  assert.deepEqual(response.json(), { id, name: "Amal Example", email });
  assert.equal(response.headers.location, `/customers/${id}`);
  await app.close();

  const reopened = openTestApp(t);
  const result = await reopened.inject(response.headers.location);
  assert.equal(result.statusCode, 200);
  assert.deepEqual(result.json(), response.json());
});

test("concurrent POSTs with the same email in different cases produce one 201 and one 409", async (t) => {
  const app = openTestApp(t);
  const email = `${randomUUID()}@example.test`;
  const results = await Promise.all([email, email.toUpperCase()].map((address) =>
    app.inject({ method: "POST", url: "/customers", payload: { name: "Amal", email: address } }),
  ));
  assert.deepEqual(results.map((result) => result.statusCode).sort(), [201, 409]);
  assert.equal(results.find((result) => result.statusCode === 409).json().code, "EMAIL_ALREADY_EXISTS");
});

test("POST rejects invalid JSON, invalid fields, and unexpected fields", async (t) => {
  const app = openTestApp(t);
  const valid = { name: "Amal", email: "amal@example.test" };
  const invalid = [
    { name: "Amal" },
    { ...valid, name: 42 },
    { ...valid, name: "  " },
    { ...valid, name: "invalid\0name" },
    { ...valid, email: "bad-address" },
    { ...valid, id: 1 },
    "{",
  ];

  for (const payload of invalid) {
    const result = await app.inject({
      method: "POST",
      url: "/customers",
      headers: { "content-type": "application/json" },
      payload,
    });
    assert.equal(result.statusCode, 400);
    assert.equal(result.json().code, "VALIDATION_ERROR");
  }
});

test("GET distinguishes malformed IDs from a missing customer", async (t) => {
  const app = openTestApp(t);
  for (const id of ["text", "0", "-1", "1.5", "1e1", "2147483648"]) {
    const result = await app.inject(`/customers/${id}`);
    assert.equal(result.statusCode, 400);
    assert.equal(result.json().code, "VALIDATION_ERROR");
  }

  const result = await app.inject("/customers/2147483647");
  assert.equal(result.statusCode, 404);
  assert.equal(result.json().code, "CUSTOMER_NOT_FOUND");
});
