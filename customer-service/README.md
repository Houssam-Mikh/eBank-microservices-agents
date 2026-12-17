# Customer service

This Node.js, TypeScript, and Express service manages customer records. It owns its PostgreSQL database, `customers_db`.

## Local links

- Default customer endpoint — [http://localhost:8083/customers](http://localhost:8083/customers)
- API docs — [http://localhost:8083/swaggeer](http://localhost:8083/swaggeer)


## API reference

[Swagger UI](http://localhost:8083/api-docs) lists all endpoints and lets you send requests from the browser when the service is running.

[openapi.yaml](openapi.yaml) defines the request and response shapes, status codes, and examples.

| Endpoint | Behavior |
| --- | --- |
| `POST /customers` | Accepts `name`, `email`, and `initialAccountType`. Returns `201` after creating the first account. |
| `GET /customers` | Lists provisioned customers by ID. |
| `GET /customers/{id}` | Gets a provisioned customer by ID. |
| `GET /customers/{id}/accounts` | Lists open accounts through account-service. Returns `404` for an unknown or pending customer. |

Choose `CURRENT_ACCOUNT` or `SAVING_ACCOUNT` for the first account. It opens with a zero balance in MAD. If account-service is unavailable, POST returns `503`. Retry with the same name, email, and account type to use the same reservation. The customer is hidden from read endpoints until provisioning succeeds.

## Run locally

Start the Config Server and [account-service](../account-service/README.md), then set `CUSTOMER_DB_URL` in `customer-service/.env`. It contains the PostgreSQL credentials and is used by migrations and startup.

Customer-service loads its listen address, port, and account-service URL from [its Config Server properties](../config-server/src/main/resources/config-repository/customer-service.properties). It connects to the Config Server at `http://127.0.0.1:8888` by default. Set `CONFIG_SERVER_URL` to use another address. Remove old `HOST`, `PORT`, and `ACCOUNT_SERVICE_URL` entries from `.env` to use the central values. Those environment variables can still override the central values for a local run.

```powershell
npm.cmd ci
npm.cmd run db:migrate
npm.cmd run build
npm.cmd start
```

## Upgrade existing data

The second customer migration preserves existing records and marks them pending. Check legacy IDs in both databases before accepting new registrations. For each previously verified customer with an open account, mark the matching row as provisioned in `customers_db`.

```sql
UPDATE customers SET provisioned = true
WHERE id = 42 AND initial_account_type IS NULL;
```

For a legacy customer with zero open accounts, resend `POST /customers` with the same name and email and the desired first account type. If old sample accounts reference IDs ahead of the customer ID sequence, align the sequence in `customers_db` with the maximum ID across both databases before creating new customers. This prevents an unrelated account from blocking a new customer's reservation.

## Follow a request through the code

1. [customer.routes.ts](src/customers/customer.routes.ts) registers the Express routes. Express parses JSON, Ajv validates the POST body, and the GET-by-ID route checks the path ID. The routes call the service and translate its outcomes into HTTP responses. [customer.contract.ts](src/customers/customer.contract.ts) exposes the request and response types generated from OpenAPI.
2. [customer.service.ts](src/customers/customer.service.ts) trims the customer name and turns repository results into business outcomes such as a duplicate email or a missing customer. The service receives a repository as an argument, so it can run independently of Express.
3. [customer.repository.ts](src/customers/customer.repository.ts) runs the SQL. The insert stores the email in lowercase, the lookup selects by primary key, and the list orders rows by ID. PostgreSQL enforces email uniqueness even during concurrent requests.
4. [app.ts](src/app.ts) connects the repository, service, and routes, and mounts Swagger UI. [server.ts](src/server.ts) checks that PostgreSQL is ready before listening and closes the connection pool on shutdown.

## Verify the build and database behavior

Run the Maven build from the repository root.

```powershell
mvn clean install
```

The root POM includes this service in the Maven reactor. The [customer-service POM](pom.xml) uses `pom` packaging because its role is to run the npm build steps. It declares its own coordinates so it can participate in the reactor without inheriting Spring Boot configuration.

Maven installs a pinned Node.js release with its bundled npm, runs `npm ci`, and runs `npm run build`. The build regenerates the OpenAPI types and compiles TypeScript into `dist/`. Run `mvn clean verify` from the repository root to verify both modules.

The integration tests use a dedicated PostgreSQL database and leave their generated customer rows there. Create a disposable database owned by the test role, point both variables at it for this PowerShell session, then run:

```powershell
$env:CUSTOMER_TEST_DB_URL = 'postgresql://USER_DB:PASSWORD_DB@127.0.0.1:5432/DB_NAME'
$env:CUSTOMER_DB_URL = $env:CUSTOMER_TEST_DB_URL
npm.cmd run db:migrate
npm.cmd run test:integration
Remove-Item Env:CUSTOMER_DB_URL, Env:CUSTOMER_TEST_DB_URL
```

