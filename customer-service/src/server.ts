import { once } from "node:events";
import { createServer } from "node:http";
import { Pool } from "pg";
import { createApp } from "./app.js";

/*
 * Entry point for the customer service. Read the environment settings,
 * configure the PostgreSQL pool, and build the Express app.
 * Start listening after the database check succeeds.
 * On shutdown, close the HTTP server and the database pool.
 */

const connectionString = process.env.CUSTOMER_DB_URL;
const port = Number(process.env.PORT ?? "8083");

if (!connectionString) {
  throw new Error("Set CUSTOMER_DB_URL to the customer PostgreSQL connection URL.");
}
if (!Number.isInteger(port) || port < 1 || port > 65_535) {
  throw new Error("PORT must be an integer between 1 and 65535.");
}

const database = new Pool({ connectionString, connectionTimeoutMillis: 5_000 });
const server = createServer(createApp(database, true));
database.on("error", (error) => console.error("Idle PostgreSQL connection failed", error));

function close() {
  process.removeListener("SIGINT", close);
  process.removeListener("SIGTERM", close);
  server.close(() => {
    void database.end().catch((error) => {
      console.error("Could not close the PostgreSQL connection pool", error);
      process.exitCode = 1;
    });
  });
}

try {
  await database.query("SELECT id, name, email, provisioned, initial_account_type, initial_account_id FROM customers LIMIT 0");
  const host = process.env.HOST ?? "127.0.0.1";
  server.listen({ port, host });
  await once(server, "listening");
  console.info(`Customer service listening on ${host}:${port}`);
  const linkHost = ["127.0.0.1", "0.0.0.0", "::"].includes(host) ? "localhost" : host;
  const urlHost = linkHost.includes(":") ? `[${linkHost}]` : linkHost;
  const baseUrl = `http://${urlHost}:${port}`;
  console.info(`Default customer endpoint — ${baseUrl}/customers`);
  console.info(`API docs — ${baseUrl}/swaggeer`);
  process.once("SIGINT", close);
  process.once("SIGTERM", close);
} catch (error) {
  console.error("Could not start customer service. Check the database and migrations.", error);
  process.exitCode = 1;
  await database.end();
}
