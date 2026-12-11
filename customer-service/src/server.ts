import { Pool } from "pg";
import { createApp } from "./app.js";

const connectionString = process.env.CUSTOMER_DB_URL;
const port = Number(process.env.PORT ?? "8083");

if (!connectionString) {
  throw new Error("Set CUSTOMER_DB_URL to the customer PostgreSQL connection URL.");
}
if (!Number.isInteger(port) || port < 1 || port > 65_535) {
  throw new Error("PORT must be an integer between 1 and 65535.");
}

const database = new Pool({ connectionString, connectionTimeoutMillis: 5_000 });
const app = createApp(database, true);
database.on("error", (error) => app.log.error({ err: error }, "Idle PostgreSQL connection failed"));
app.addHook("onClose", async () => database.end());

async function close() {
  try {
    await app.close();
  } catch (error) {
    app.log.error({ err: error }, "Could not shut down customer service");
    process.exitCode = 1;
  }
}

try {
  await database.query("SELECT id, name, email FROM customers LIMIT 0");
  await app.listen({ port, host: process.env.HOST ?? "127.0.0.1" });
  process.once("SIGINT", () => { void close(); });
  process.once("SIGTERM", () => { void close(); });
} catch (error) {
  app.log.error({ err: error }, "Could not start customer service. Check the database and migrations.");
  process.exitCode = 1;
  await close();
}
