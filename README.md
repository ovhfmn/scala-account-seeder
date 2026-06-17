# Account Seeder
Part of the [Scala Banking Platform](https://github.com/ovhfmn/scala-banking-platform).

A one-time developer tool that seeds the Account Service with the card data based on 
[Kaggle — Transactions Fraud Datasets](https://www.kaggle.com/datasets/computingvictor/transactions-fraud-datasets)
The [Transaction-simulator](https://github.com/ovhfmn/scala-transaction-simulator) replays real transaction history against live accounts. Those accounts must exist in PostgreSQL before any transactions are fired.

> Not a service. Runs once, exits, never appears in docker-compose.
---

## What it does
Reads `card_totals.csv`, maps each row to an account, and calls `POST /accounts` on the Account Service for every client.
Safe to re-run — duplicate accounts return HTTP 409 and are counted as skipped, not failures.

Each account is seeded with:
- `initialBalance` — based on pre-aggregated credit_limit with a ratio `credit_limit` / 3.5.
- `overdraftLimit` — based on initialBalance with a ratio `initialBalance` x 0.7.

## Prerequisites
1. Remove `$` sign from `credit_limit` column
2. Aggregate the `credit_limit` for each `id` 
```
awk -F',' 'NR == 1 { print "client_id,credit_limit" } NR > 1 { sum[$2] += $10 } END { for (id in sum) print id "," sum[id] }' cards_data.csv > card_totals.csv
```
3. docker compose up
---

## Tech stack

| ||
|-------------|--|
| Language    | Scala 3 |
| Effects     | Cats Effect 3 |
| HTTP client | http4s Ember |
| CSV parsing | fs2-io (streaming, no full file load) |
| JSON        | Circe |
| Logging     | Log4Cats + Logback |
| Build       | sbt + sbt-assembly |

---

## Usage

**Arguments:**

| Argument | Default | Description |
|---|---|---|
| `csv-path` | required | Path to `cards_data.csv` |
| `service-url` | `http://localhost:8081` | Account Service base URL |
| `parallelism` | `8` | Concurrent HTTP calls |
```bash
sbt assembly
java -jar account-seeder.jar <csv-path> [service-url] [parallelism]
```

Or without assembling:

```bash
sbt "runMain seeder.Main data/cards_data.csv http://localhost:8081 8"
```

## Verify
```
docker exec -it banking_postgres psql -U banking_user -d banking_db -c "select * from accounts"
```
---

## CSV format

Required columns (resolved by header name — column order does not matter):

| Column | Type | Used as |
|---|---|---|
| `client_id` | String | Account ID |
| `credit_limit` | Numeric | `initialBalance` and `overdraftLimit` source |

All other columns are ignored.

---

## Output

```
Seed complete — created=3521 skipped=0 failed=2
```

Exit codes: 
- `0` all accounts created or already existed
- `1` one or more rows failed 
- `2` bad arguments or unreachable service.

---

## Design decisions

**Streaming CSV** — the file is never loaded into memory. Rows are streamed via fs2-io, parsed, and processed concurrently. Safe for arbitrarily large files.

**Idempotent** — re-running against a seeded database produces `skipped=N, failed=0`. No duplicates, no errors.

**Header-by-name resolution** — column access uses the header row, not positional index. Safe against column reordering across dataset versions.

**Parallelism via `parEvalMap`** — bounded concurrency without manual thread management. Default 4 saturates the Account Service without overwhelming it.

---

## Limitations
- No retry logic — failed rows are logged and counted. Re-run the seeder to retry.
