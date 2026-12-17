# Account service

`account-service` is the Spring Boot module that manages bank accounts, balances, and transaction history. It stores its data in PostgreSQL and exposes the account API on port `8082`.

## Run locally

1. Use Java 21 and start PostgreSQL. Create an empty database named `accounts_db`.
2. Create `account-service/.env` with `ACCOUNT_DB_PASSWORD=your-local-password`. The file is ignored by Git. The default connection uses PostgreSQL at `localhost:5432` with the `postgres` user. Change the datasource settings in the [Config Server's postgres configuration](../config-server/src/main/resources/config-repository/account-service-postgres.properties) if your local setup differs.
3. Run `.\start-services.ps1` from the repository root to start all services. For an Account Service-only launch, follow the next section.

Open [Swagger UI](http://localhost:8082/swagger-ui/index.html) or [the OpenAPI document](http://localhost:8082/v3/api-docs). Hibernate creates missing tables in an empty database with `ddl-auto=update`. If you reuse a database from before `DELETED` was introduced, its existing `account_status_check` constraint must also allow `DELETED`.

## Load configuration from Config Server

The root launcher supplies the service name, the `postgres` profile, and a required Config Server import. To launch Account Service on its own, start Config Server from the repository root with `mvn -pl config-server spring-boot:run`. Then run the following from the `account-service` directory in a second terminal.

```powershell
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.arguments=--spring.application.name=account-service --spring.profiles.active=postgres --spring.config.import=configserver:http://127.0.0.1:8888,optional:file:./.env[.properties],optional:file:../.env[.properties]'
```

In IntelliJ, use those three `--spring.*` options as program arguments and set the working directory to `account-service`. The optional file imports load local environment values. Config Server supplies the datasource password reference, and Account Service resolves it using `ACCOUNT_DB_PASSWORD`.

Open [account-service info](http://localhost:8082/actuator/info) and check that `app.config-source` says `Spring Cloud Config`. That value comes from the [server-side account configuration](../config-server/src/main/resources/config-repository/account-service.properties). Set the database password through the account service's local environment.

## Business layer

[EbankServiceDefault](src/main/java/org/java/review/accountservice/service/EbankServiceDefault.java) applies the account rules and coordinates the repositories.

### Accounts by customer

- `GET /accounts?customerId=42` lists that customer's open accounts. An ID with no matches returns an empty array.
- A customer can have one open `CURRENT_ACCOUNT` and one open `SAVING_ACCOUNT`. Creating a duplicate type or changing to one returns `409 Conflict`.
- Closing an account requires a zero balance and another open account for the customer.

After Hibernate has created the `account` table, apply the [open-account unique index](src/main/resources/db/001_open_account_type.sql) to `accounts_db` to enforce the type rule at the database level. This query identifies legacy duplicates for review before applying the index.

```sql
SELECT customer_id, type, count(*)
FROM account
WHERE closed_at IS NULL
GROUP BY customer_id, type
HAVING count(*) > 1;
```

- **Create.** An account gets a generated UUID, a creation timestamp, and status `CREATED`. The request specifies `CURRENT_ACCOUNT` or `SAVING_ACCOUNT`, a currency, a positive customer ID, and a finite nonnegative opening balance. Saving the account and its opening `CREDIT` entry takes one database transaction, including when the opening balance is zero.
- **Update.** A PATCH can change the account type, the status, or both. The request must contain at least one of those fields. The status transition is checked before either field is changed. Use the credit and debit operations to change the balance.
- **Credit and debit.** Both require an `ACTIVATED` account and a finite amount greater than zero. Credit adds to the balance. Debit subtracts from it and rejects amounts greater than the available balance. A debit equal to the balance is allowed. Each successful operation saves the new balance and a transaction entry together.
- **Delete.** The balance must be zero and the customer must have another open account. Deletion sets the status to `DELETED` and records `closedAt`. The account row and its transactions are retained. Closed accounts disappear from account reads and their history endpoint returns `404`.
- **Transaction history.** Each page belongs to one account and is ordered by transaction timestamp descending, with transaction ID descending to break ties. The opening credit and later credits and debits use the same transaction response format.

Account updates, deletions, credits, and debits acquire a write lock on the account row inside a database transaction. The status and balance checks run while the lock is held so competing writes cannot use the same stale balance or change the account during closure.

### Status transitions

| Current status | Allowed changes through PATCH |
| --- | --- |
| `CREATED` | `ACTIVATED` |
| `ACTIVATED` | `BLOCKED` |
| `BLOCKED` | `ACTIVATED` |
| `DELETED` | None |

Repeating the current status is allowed for open accounts. Only the delete operation sets `DELETED`.

## HTTP API

| Method and path | Input and result |
| --- | --- |
| `POST /accounts/save` | Query or form parameters `initialBalance`, `type`, `currency`, and `customerId`. Returns the created account. |
| `GET /accounts` | Returns all open accounts. |
| `GET /accounts/{accountId}` | Returns one open account. |
| `PATCH /accounts/{accountId}` | JSON body with `type`, `status`, or both. Returns the updated account. |
| `POST /accounts/credit` | Query or form parameters `accountId` and `amount`. Returns the credit entry. |
| `POST /accounts/debit` | Query or form parameters `accountId` and `amount`. Returns the debit entry. |
| `GET /accounts/{accountId}/transactions` | Optional query parameters `page` and `size`. Returns `content`, `page`, `size`, `totalElements`, and `totalPages`. |
| `DELETE /accounts/{accountId}` | Closes a zero-balance account when the customer has another open account. Returns `204 No Content`. |

History uses zero-based pages and defaults to `page=0` and `size=20`. Page size must be between 1 and 100. An out-of-range page returns empty `content` with the account's pagination totals.

Invalid input returns `400`. An unknown or closed account returns `404`. A duplicate open account type, unsupported status transition, movement on an inactive account, or closure of a funded or last open account returns `409`. Insufficient funds currently uses the controller's generic `500` handler. Errors have an `errorMessage` field.

### Example workflow

```powershell
$account = curl.exe -fsS -X POST "http://localhost:8082/accounts/save?initialBalance=100&type=SAVING_ACCOUNT&currency=MAD&customerId=1" | ConvertFrom-Json
$id = $account.id

'{"status":"ACTIVATED"}' | curl.exe -fsS -X PATCH -H "Content-Type: application/json" --data-binary '@-' "http://localhost:8082/accounts/$id"
curl.exe -fsS -X POST "http://localhost:8082/accounts/debit?accountId=$id&amount=25"
curl.exe -fsS "http://localhost:8082/accounts/$id/transactions?page=0&size=20"
```

The history contains the 25 MAD debit followed by the 100 MAD opening credit.

## Code structure and tests

- [`domain`](src/main/java/org/java/review/accountservice/domain) contains the JPA entities `Account` and `AccountTransaction` and their enums. Each transaction references its account.
- [`repository`](src/main/java/org/java/review/accountservice/repository) contains the Spring Data JPA queries, including the locked account lookup and the paginated transaction query.
- [`service`](src/main/java/org/java/review/accountservice/service) owns the account rules and transaction boundaries.
- [`dto`](src/main/java/org/java/review/accountservice/dto) contains the request and response records. Request DTOs use Bean Validation. Response DTOs define the public JSON fields.
- [`rest`](src/main/java/org/java/review/accountservice/rest) handles HTTP binding, response mapping, and errors. `UpdateAccountRequestValidator` checks that PATCH supplies at least one editable field.

From `account-service`, run `.\mvnw.cmd test`. The [service tests](src/test/java/org/java/review/accountservice/service/EbankServiceDefaultTest.java) use mocked repositories to check business rules and writes. The [controller tests](src/test/java/org/java/review/accountservice/rest/EBankRestControllerTest.java) use MockMvc to check request validation, status codes, and response JSON. Both suites run without PostgreSQL.
