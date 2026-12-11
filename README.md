# Card Service

A Java 21 / Spring Boot service for customer and card management, transaction
processing, and event publishing. PostgreSQL stores application data, Kafka carries
transaction events, and Prometheus/Grafana provide monitoring.

## Project status

The current implementation includes:

- Customer and card creation and lookup
- Card status and spending-limit updates
- Purchase and cash-withdrawal transactions, plus reversal of approved transactions
- Request validation and structured API error responses
- HTTP idempotency using the `Idempotency-Key` header
- Transaction request IDs to prevent duplicate requests
- A per-card daily limit of 10,000 TRY, calculated by UTC calendar day
- A PostgreSQL transactional outbox with up to three publish attempts
- Kafka consumer retries and a dead-letter topic
- Flyway database migrations
- Actuator, Micrometer, Prometheus, and Grafana monitoring

## Technology

- Java 21
- Spring Boot 3.5
- Spring Web, Validation, Data JPA, and Spring Kafka
- PostgreSQL 17 and Flyway
- Apache Kafka
- Micrometer and Prometheus
- Grafana
- Maven Wrapper and Docker Compose

## Architecture

```text
HTTP client
    |
    v
Spring Boot API --> PostgreSQL
                        |
                        v
                  Transaction outbox
                        |
                        v
                      Kafka --> Consumer --> Dead-letter topic

Spring Boot Actuator --> Prometheus --> Grafana
```

The transaction and its outbox event are stored together. A scheduled publisher
checks pending outbox events every five seconds. Failed events are retried up to
three times in total before being marked `FAILED`. Kafka consumer failures are
retried up to three times before the message is sent to the
`transaction-events-dlt` topic.

## Run with Docker Compose

Requirements: Docker with the Compose plugin.

1. Create a local environment file:

   ```bash
   cp .env.example .env
   ```

2. Start the application and its dependencies:

   ```bash
   docker compose up -d --build
   ```

3. Check service status and application logs:

   ```bash
   docker compose ps
   docker compose logs -f card-service
   ```

The sample environment uses the Compose Kafka listener at `kafka:9092`.
For local development without Docker, the application defaults to PostgreSQL at
`localhost:5432` and Kafka at `localhost:9092`; these can be overridden with the
`SPRING_DATASOURCE_*` and `SPRING_KAFKA_BOOTSTRAP_SERVERS` environment variables.

Flyway applies database migrations at application startup. Before applying the
latest migration to an existing database, check that the transaction request IDs,
original transaction IDs, and card-limit card IDs do not contain duplicates;
the new unique constraints require those values to be unique.

## API

Base URL: `http://localhost:8080`

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/customers` | Create a customer |
| `GET` | `/api/customers/{customerId}/cards` | List a customer's cards |
| `POST` | `/api/cards` | Create a card |
| `GET` | `/api/cards/{id}` | Get a card |
| `GET` | `/api/cards/customer/{customerId}/active-cards` | List active cards |
| `GET` | `/api/cards/customer/{customerId}/active` | List active cards |
| `PATCH` | `/api/cards/{cardId}/status` | Update card status |
| `GET` | `/api/cards/{cardId}/limit` | Get card limit |
| `PATCH` | `/api/cards/{cardId}/limit` | Update card limit |
| `POST` | `/api/transactions` | Create a purchase or cash withdrawal |
| `GET` | `/api/transactions/card/{cardId}` | List card transactions |
| `POST` | `/api/transactions/{transactionId}/reverse` | Reverse an approved transaction |

Transaction creation requires an `Idempotency-Key` header containing 1–128
characters. Repeating the same key and payload returns the stored response; using
the same key with a different payload returns `409 Conflict`. The JSON request also
requires a unique `requestId`.

Only `PURCHASE` and `CASH_WITHDRAWAL` are accepted by the create-transaction
endpoint. A TRY transaction is declined if it would exceed either the available
card limit or the 10,000 TRY daily limit. Updating a card limit preserves the
amount already spent.

Example request:

```bash
curl -X POST http://localhost:8080/api/transactions \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: example-transaction-001' \
  -d '{
    "cardId": "00000000-0000-0000-0000-000000000001",
    "requestId": "00000000-0000-0000-0000-000000000002",
    "amount": 125.50,
    "currency": "TRY",
    "type": "PURCHASE"
  }'
```

## API documentation and monitoring

| Service | URL |
|---|---|
| Swagger UI | `http://localhost:8080/swagger-ui.html` |
| OpenAPI document | `http://localhost:8080/api-docs` |
| Application health | `http://localhost:8080/actuator/health` |
| Prometheus metrics endpoint | `http://localhost:8080/actuator/prometheus` |
| Prometheus UI | `http://localhost:9090` |
| Grafana | `http://localhost:3000` |
| SonarQube | `http://localhost:9000` |

Prometheus scrapes the application at `card-service:8080`. Custom transaction
metrics are exposed as `card.transactions.processed`, tagged by business status.
Grafana admin credentials are configured through `.env`. Configure the SonarQube
admin password in SonarQube itself; neither service should retain default or sample
credentials when exposed beyond local development.

## Build and tests

Run the complete Maven verification, including tests and packaging:

```bash
./mvnw clean verify
```

The current test suite uses unit tests and an application-context test. Dedicated
Testcontainers-based PostgreSQL/Kafka integration and end-to-end tests are not
currently configured.

## Current limitations

- Kafka consumer-side business processing is not idempotent yet.
- There is no API rate limiting or circuit-breaker configuration.
- The database migration adding unique constraints should be checked against
  existing data before deployment.
- The Docker Compose stack is intended for local development, not production.

## Security

Do not commit credentials or environment-specific secrets. Store local values in
`.env` and use `.env.example` only as a template. Change default credentials before
exposing any service outside a trusted local environment.
