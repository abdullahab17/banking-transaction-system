# Ledger · Banking Transaction System

Ledger is a local banking demo with a browser dashboard and a REST API. Register a profile, open accounts, deposit and withdraw funds, transfer between accounts, and review transaction history. The app scores each transaction for risk before moving money.

## Run locally

1. Install and start Docker Desktop with Linux containers enabled.
2. Open a terminal in the folder containing `docker-compose.yml`.
3. Build and start the app and its PostgreSQL database.

   ```bash
   docker compose up -d --build --wait
   ```

4. Open [Ledger](http://localhost:8080/) in your browser. In Docker Desktop, **Containers** shows the `banking-transaction-system` group with the app and database. Both should be healthy.

| Where | What it does |
|---|---|
| [Ledger dashboard](http://localhost:8080/) | Sign in and manage your accounts |
| [Swagger UI](http://localhost:8080/swagger-ui.html) | Explore and call the REST API |
| [Health check](http://localhost:8080/actuator/health) | Check whether the app is running. Look for `"status":"UP"` |

To check or stop the services, run these commands from the same directory. PostgreSQL keeps your local data in a Docker volume when the services stop.

```bash
docker compose ps
docker compose logs --tail=80 app db
docker compose stop
```

## Try the dashboard

### 1. Sign in or register

Open the dashboard and choose **Create a profile** if this is your first visit. Enter your name, email, and a password of 8–72 characters with at least one letter and one number. Use the same credentials if you previously registered through Swagger.

### 2. Open and fund an account

- Click **New account**, enter `EUR`, and click **Create account**.
- Select your new account in the balance card.
- Click **Deposit**, enter `50.00`, optionally enter a description, and submit. Confirm that the balance and **Transaction activity** reflect the deposit. You can try **Withdraw** the same way using an amount within the available balance.

### 3. Transfer to another account

The recipient field takes the **full account number of an account that already exists in Ledger**. The app generates a 22-character demo number beginning with `DE`. Use the recipient’s **Copy** button or ask the recipient to share the number displayed in their dashboard. The source and recipient must be different accounts with the same currency. Ledger demo numbers work within this app.

To test a transfer using two of your own accounts:

1. Create a second `EUR` account.
2. Select the second account and click **Copy** next to its account number.
3. Switch back to the funded account and click **Transfer**.
4. Paste the copied number into **Recipient account number**, enter `10.00`, and submit.
5. Check both accounts. With an initial deposit of €50 and no withdrawals, a completed transfer leaves €40 in the sending account and €10 in the receiving account.

### 4. Review activity

Select an account to see its transaction history, newest first. Each row shows the amount, status, and risk score. Expand **Reasons** when available to see which rules contributed to the score. A blocked transaction appears in the history and leaves balances unchanged.

## Use Swagger UI

1. Open [Swagger UI](http://localhost:8080/swagger-ui.html).
2. On `POST /api/v1/auth/register`, click **Try it out**, enter the JSON below, and click **Execute**. If the profile already exists, call `POST /api/v1/auth/login` with only the email and password.

   ```json
   {
     "fullName": "Alice Example",
     "email": "alice@example.com",
     "password": "Passw0rd123"
   }
   ```

3. Copy the value of `token` from the successful response. Click **Authorize**, paste the raw JWT, and confirm. Swagger adds the `Bearer` prefix automatically.
4. Create an account with `POST /api/v1/accounts` and `{"currency":"EUR"}`. Use the returned `id` in account URLs and the returned `accountNumber` as a transfer destination.
5. For deposits or withdrawals, send `{"amount":50.00,"description":"Test deposit"}` with an amount appropriate for the operation. For a transfer, send fields like these, replacing both account identifiers with your own test values.

   ```json
   {
     "sourceAccountId": 1,
     "targetAccountNumber": "PASTE_RECIPIENT_ACCOUNT_NUMBER",
     "amount": 10.00,
     "description": "Test transfer"
   }
   ```

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/v1/auth/register` | Register and receive a JWT |
| POST | `/api/v1/auth/login` | Sign in and receive a JWT |
| POST | `/api/v1/accounts` | Create an account |
| GET | `/api/v1/accounts` | List your accounts |
| GET | `/api/v1/accounts/{id}` | View your account details |
| POST | `/api/v1/accounts/{id}/deposits` | Deposit funds |
| POST | `/api/v1/accounts/{id}/withdrawals` | Withdraw funds |
| POST | `/api/v1/transfers` | Transfer funds |
| GET | `/api/v1/accounts/{id}/transactions?page=0&size=20` | View paginated transaction history |

Account and transaction endpoints require a JWT. If you send requests outside Swagger, use the HTTP header `Authorization: Bearer <token>`.

### Common problems

| What you see | What to check |
|---|---|
| Browser cannot connect to port 8080 | Start Docker Desktop, run Compose from the project directory, and check `docker compose ps` and the app logs. |
| `400` with “Email must be valid” | Replace Swagger’s example value with an email such as `alice@example.com`. |
| `400` on account creation | Use a three-letter uppercase currency code, for example `EUR`. |
| `401 Unauthorized` in Swagger | Sign in again and paste only the raw JWT into **Authorize**. The generated header should have one `Bearer` prefix followed by the token. |
| Transfer rejected | Check the full recipient account number, available balance, and matching currencies. If the transaction is marked **Blocked**, review the risk reasons in Activity. |

## How it works

The dashboard uses HTML, CSS, and JavaScript served by Spring Boot. It calls the same REST endpoints exposed in Swagger. The backend runs on Java 21 and uses Spring Security, Spring Data JPA, PostgreSQL 16, and Flyway migrations.

- **Authentication.** Passwords are hashed with BCrypt. The API uses short-lived JWTs. Users can access their own accounts and transaction history.
- **Money movement.** The backend uses `BigDecimal` and database constraints for balances. Transfers lock the affected rows in a consistent order, and both balance updates happen in one database transaction.
- **Risk scoring.** The engine considers unusual amounts, large amounts, outgoing transactions that drain most of a balance, high transaction frequency, and overnight activity in Europe/Berlin.

| Score | Level | Outcome |
|---|---|---|
| 0–39 | Low | Processed |
| 40–69 | Medium | Processed with risk reasons |
| 70–100 | High | Blocked and recorded in history |

This portfolio project uses demo funds and internal account numbers. The risk engine uses statistical checks and rules, and the app does not connect to external payment networks.

## Development

To run Spring Boot directly, install JDK 21 and Maven 3.9+, then start the database with `docker compose up -d db` and run `mvn spring-boot:run`. Stop the Compose app first with `docker compose stop app` if it is already using port 8080.

```bash
mvn verify
```

Unit tests exercise the risk engine. Integration tests use an in-memory H2 database and cover authentication, ownership, deposits, withdrawals, transfers, and transaction history. The JaCoCo coverage report is under `target/site/jacoco/index.html`. GitHub Actions runs the Maven build and tests and builds the Docker image.

### Local configuration

| Setting | Default | Applies to |
|---|---|---|
| `POSTGRES_DB` | `banking` | Compose database name |
| `POSTGRES_USER` | `banking` | Compose database user |
| `POSTGRES_PASSWORD` | `banking` | Compose database password |
| `DB_URL` | `jdbc:postgresql://localhost:5432/banking` | Direct Spring Boot run |
| `DB_USERNAME`, `DB_PASSWORD` | `banking` | Direct Spring Boot credentials |
| `JWT_SECRET` | Built-in development key | Base64-encoded signing key of at least 32 bytes |

The defaults are for local development. To customize Compose, copy `.env.example` to `.env` and replace its placeholder values before starting the services. Keep `.env` out of Git.
