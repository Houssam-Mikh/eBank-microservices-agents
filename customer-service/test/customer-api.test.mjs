import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { once } from "node:events";
import { createServer } from "node:http";
import { test } from "node:test";
import { Pool } from "pg";
import { createApp } from "../dist/app.js";

const connectionString = process.env.CUSTOMER_TEST_DB_URL;
assert.ok(connectionString, "Set CUSTOMER_TEST_DB_URL to a migrated test database.");

async function openTestApp(t) {
  const database = new Pool({ connectionString, connectionTimeoutMillis: 5_000 });
  const server = createServer(createApp(database));
  server.listen(0, "127.0.0.1");
  await once(server, "listening");
  const baseUrl = `http://127.0.0.1:${server.address().port}`;

  async function close() {
    if (!server.listening) return;
    try {
      await new Promise((resolve, reject) => {
        server.close((error) => error ? reject(error) : resolve());
      });
    } finally {
      await database.end();
    }
  }

  t.after(close);
  return {
    close,
    request(path, options) {
      return fetch(baseUrl + path, options);
    },
  };
}

test("POST creates a normalized customer that a new app instance can retrieve", async (t) => {
  const app = await openTestApp(t);
  const email = `${randomUUID()}@example.test`;
  const response = await app.request("/customers", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ name: "  Amal Example  ", email: email.toUpperCase() }),
  });
  assert.equal(response.status, 201);
  const customer = await response.json();
  const { id } = customer;
  const location = response.headers.get("location");
  assert.ok(Number.isInteger(id) && id > 0);
  assert.deepEqual(customer, { id, name: "Amal Example", email });
  assert.equal(location, `/customers/${id}`);
  await app.close();

  const reopened = await openTestApp(t);
  const result = await reopened.request(location);
  assert.equal(result.status, 200);
  assert.deepEqual(await result.json(), customer);
});

test("concurrent POSTs with the same email in different cases produce one 201 and one 409", async (t) => {
  const app = await openTestApp(t);
  const email = `${randomUUID()}@example.test`;
  const results = await Promise.all([email, email.toUpperCase()].map((address) =>
    app.request("/customers", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ name: "Amal", email: address }),
    }),
  ));
  assert.deepEqual(results.map((result) => result.status).sort(), [201, 409]);
  const conflict = results.find((result) => result.status === 409);
  assert.equal((await conflict.json()).code, "EMAIL_ALREADY_EXISTS");
});

test("POST rejects invalid JSON, invalid fields, and unexpected fields", async (t) => {
  const app = await openTestApp(t);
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
    const result = await app.request("/customers", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: typeof payload === "string" ? payload : JSON.stringify(payload),
    });
    assert.equal(result.status, 400);
    assert.equal((await result.json()).code, "VALIDATION_ERROR");
  }

  const unsupported = await app.request("/customers", {
    method: "POST",
    headers: { "content-type": "application/xml" },
    body: "<customer />",
  });
  assert.equal(unsupported.status, 415);
  assert.equal((await unsupported.json()).code, "VALIDATION_ERROR");
});

test("GET distinguishes malformed IDs from a missing customer", async (t) => {
  const app = await openTestApp(t);
  for (const id of ["text", "0", "-1", "1.5", "1e1", "2147483648"]) {
    const result = await app.request(`/customers/${id}`);
    assert.equal(result.status, 400);
    assert.equal((await result.json()).code, "VALIDATION_ERROR");
  }

  const result = await app.request("/customers/2147483647");
  assert.equal(result.status, 404);
  assert.equal((await result.json()).code, "CUSTOMER_NOT_FOUND");
});

test("GET /customers lists all customers in ascending ID order", async (t) => {
  const app = await openTestApp(t);
  const before = await app.request("/customers");
  assert.equal(before.status, 200);
  const expected = await before.json();
  assert.ok(Array.isArray(expected));

  for (const name of ["Zahra", "Amal"]) {
    const response = await app.request("/customers", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ name, email: `${randomUUID()}@example.test` }),
    });
    assert.equal(response.status, 201);
    expected.push(await response.json());
  }

  const after = await app.request("/customers");
  assert.equal(after.status, 200);
  assert.deepEqual(await after.json(), expected.sort((a, b) => a.id - b.id));
});
