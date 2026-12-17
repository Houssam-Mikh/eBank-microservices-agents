# eBank

eBank is a local microservices project for managing customers and bank accounts. The services communicate over HTTP and own separate PostgreSQL databases.

| Service | Stack | Database | Local links |
| --- | --- | --- | --- |
| Config Server | Java 21 and Spring Cloud Config | — | [Account settings](http://localhost:8888/account-service/postgres) · [Customer settings](http://localhost:8888/customer-service/default) |
| [Account service](account-service/README.md) | Java 21 and Spring Boot | `accounts_db` | [Accounts](http://localhost:8082/accounts) · [Swagger UI](http://localhost:8082/swagger-ui/index.html) |
| [Customer service](customer-service/README.md) | Node.js, TypeScript, and Express | `customers_db` | [Customers](http://localhost:8083/customers) · [Swagger UI](http://localhost:8083/swaggeer) |

The customer service creates customer records and calls the account service to open the first account. The account service owns balances, account status, and transaction history. A customer can have one open current account and one open savings account. An account with a zero balance can be closed if the customer has another open account.

## Prepare PostgreSQL

Use Java 21, Maven, PostgreSQL, and Windows PowerShell. For the migration command below, use Node.js 24 or newer. The Maven build installs its own pinned Node.js version.

1. Create `accounts_db` and set `ACCOUNT_DB_PASSWORD` in `account-service/.env`. [Account database setup](account-service/README.md#run-locally)
2. Create `customers_db` and set `CUSTOMER_DB_URL` in `customer-service/.env`. Apply the customer migrations from the repository root with the following commands. [Customer database setup](customer-service/README.md#run-locally)

```powershell
Push-Location customer-service
npm.cmd ci
npm.cmd run db:migrate
Pop-Location
```

After account-service first starts and Hibernate creates the `account` table, apply the [open-account unique index](account-service/src/main/resources/db/001_open_account_type.sql) in `accounts_db`. If you're reusing existing databases, review [older account data](account-service/README.md#accounts-by-customer) and [older customer records](customer-service/README.md#upgrade-existing-data) before upgrading.

## Run the services

From the repository root, run:

```powershell
.\start-services.ps1
```

The script builds the modules, then starts them in this order.

1. **Config Server** on port `8888`. The launcher waits for it to serve configuration for both services.
2. **Account Service** on port `8082` by default. The launcher waits for its account API to respond.
3. **Customer Service** on port `8083` by default. It uses the Account Service API to open a customer's first account.

The launcher supplies the Account Service bootstrap settings and reads both service ports from Config Server. Logs go to `target/service-logs/`.

If you need different ports, run `.\start-services.ps1 -ConfigPort 8188 -AccountPort 8182 -CustomerPort 8183`. Change shared settings in the [Config Server repository](config-server/src/main/resources/config-repository/).

## Stop the services

Press **Ctrl+C** in the launcher terminal or run this command from the repository root in a second terminal.

```powershell
.\stop-services.ps1
```

The launcher stops its processes in reverse order. PostgreSQL and services launched independently, such as from IntelliJ, keep running.

## Try the APIs

1. In [customer Swagger UI](http://localhost:8083/swaggeer), execute `POST /customers` with a name, a fresh email address, and an `initialAccountType` of `CURRENT_ACCOUNT` or `SAVING_ACCOUNT`.
2. Copy the returned customer ID and execute `GET /customers/{id}/accounts`. The response includes the zero-balance first account.
3. In [account Swagger UI](http://localhost:8082/swagger-ui/index.html), execute `GET /accounts` with the same `customerId` to see the account from the service that owns it.

## Build and test

```powershell
mvn clean verify
```

The [root POM](pom.xml) builds both Spring modules, runs the account tests, and delegates the customer module's TypeScript build to npm. The customer integration tests run separately against a disposable PostgreSQL database. [Customer integration tests](customer-service/README.md#verify-the-build-and-database-behavior)
