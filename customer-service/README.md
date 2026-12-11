# Customer service

This Node.js, TypeScript, and Express service manages customer records. It owns its PostgreSQL database, `customers_db`.

## Local links

- Default customer endpoint — [http://localhost:8083/customers](http://localhost:8083/customers)
- API docs — [http://localhost:8083/swaggeer](http://localhost:8083/swaggeer)


## API reference

[Swagger UI](http://localhost:8083/api-docs) lists all endpoints and lets you send requests from the browser when the service is running.

[openapi.yaml](openapi.yaml) defines the request and response shapes, status codes, and examples.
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

