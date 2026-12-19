# Payment Gateway

A Razorpay-shaped payment gateway built as a course project. Merchants sign up, mint API keys, create orders and take
payments by card, UPI or net banking. Card numbers are tokenised into an encrypted vault, every payment moves through a
strict state machine, state changes leave through a transactional outbox and reach merchants as signed webhooks, and a
nightly job settles collected money to each merchant's bank account. Spring Boot 4.1 on Java 21, with PostgreSQL, Redis
and Kafka. The bank, the card rails and the payout API are stubs with a simulator that plays the bank calling back
later, so the whole flow runs on a laptop.

## What's built

- Merchant signup and login (JWT), profile and simulated KYC
- API keys with BCrypt-hashed secrets, rotation with a 24h grace window, Redis cache
- Per-key rate limiting with four interchangeable algorithms (fixed window, sliding window, sliding window in Lua, token
  bucket)
- Idempotency keys for all mutating requests: claim in Redis, cache the response for 24h, replay on retry
- Card vault with envelope encryption (per-card AES-GCM key wrapped by a master key); CVV never stored
- Orders and payments with pessimistic locking and a table-driven state machine; every transition logged
- Payment adapters per rail, stub processors, and a bank-callback simulator with chaos modes
- Transactional outbox relayed to Kafka, one topic per aggregate, keyed by merchant
- Webhook delivery: HMAC-SHA256 signed, Redis delay queue, exponential backoff over seven attempts, dead-letter queue
  with replay
- Nightly settlement: fee and GST deducted, payout initiated, payments marked settled in one transaction
- JPA auditing on every table; one JSON error shape with machine-readable codes

## Architecture at a glance

```
Request path
  dashboard  ──Bearer JWT──►  JwtAuthenticationFilter  ──►  IdempotencyFilter ─┐
  merchant   ──Basic key───►  ApiKeyAuthenticationFilter ─►  IdempotencyFilter ─┤
                              (cache · BCrypt · rate limit)                    ▼
                                                                controllers → services → Postgres
                                                                         │ same transaction
                                                                         ▼
Event path                                                        outbox_event (PENDING)
  OutboxPoller (5s, SKIP LOCKED) ──► Kafka (key = merchantId) ──► WebhookKafkaConsumer
                                                                         │ sign per target
                                                                         ▼
  Redis ZSET (due time) ◄──re-enqueue with backoff──  WebhookDeliveryExecutor ◄── scheduler (1s, virtual threads)
                                                           │ 2xx → DELIVERED
                                                           └ 7 failures → DEAD → dlq_event (replayable)

Nightly (23:00 Asia/Kolkata)
  SettlementEngine ──► per ACTIVE merchant, one virtual thread, one transaction:
      lock CAPTURED unsettled payments → gross/fee/GST/net → settlement + links
      → bank transfer stub → mark payments SETTLED → simulator confirms → outbox event
```

## Getting started

Prerequisites: Java 21, Docker.

```bash
docker compose up -d        # Postgres 18, Redis 7, Kafka (KRaft), Kafka UI, RedisInsight
./mvnw spring-boot:run      # http://localhost:8080
```

| Console      | URL                   |
|--------------|-----------------------|
| Kafka UI     | http://localhost:8090 |
| RedisInsight | http://localhost:8091 |

Environment variables (both optional):

| Variable                  | Default          | Used by                                                         |
|---------------------------|------------------|-----------------------------------------------------------------|
| `POSTGRES_USER`           | `neelbahurupi`   | docker-compose; the app connects as the OS user with trust auth |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | `spring.kafka.bootstrap-servers`                                |

The schema is created on first run by `spring.jpa.hibernate.ddl-auto=update`. There are no migrations; if an entity's
column definition changes, drop and recreate the database (`docker compose down -v`).

## Configuration

All in `src/main/resources/application.yaml`.

| Property                                                       | Default                          | Meaning                                                                                                                               |
|----------------------------------------------------------------|----------------------------------|---------------------------------------------------------------------------------------------------------------------------------------|
| `app.rate-limit.method`                                        | `fixed`                          | `fixed` · `sliding` · `sliding-lua` · `token-bucket`                                                                                  |
| `app.rate-limit.use-case.api-key.request-per-minute`           | **`2`**                          | Requests per minute per API key. **Set this to 600 or so before following the walkthrough** — at 2 you will see `429` within seconds. |
| `payment.simulator.chaos-mode`                                 | `NORMAL`                         | `NORMAL` · `SUCCESS` · `FAILURE` · `TIMEOUT` · `SLOW`                                                                                 |
| `payment.simulator.poll-interval-ms`                           | `5000`                           | How often the bank simulator sweeps `AUTHORIZING` payments                                                                            |
| `payment.simulator.method-simulations.<CARD\|UPI\|NETBANKING>` | per method                       | `min-delay-seconds`, `max-delay-seconds`, `success-rate`                                                                              |
| `payment.order.default.expiry.minutes`                         | `30` (code default, not in yaml) | Order expiry when the request gives none                                                                                              |
| `app.kafka.topics.<payment\|order\|refund\|settlement>`        | `*.events`                       | Topic per aggregate type                                                                                                              |
| `app.webhook.delivery.redis-key`                               | `webhook-retry`                  | The delivery sorted set                                                                                                               |
| `spring.task.scheduling.pool.size`                             | `4`                              | Shared by the five `@Scheduled` jobs                                                                                                  |
| `vault.master-key`                                             | committed dev value              | Base64 AES key (16/24/32 bytes); wraps card DEKs and webhook secrets                                                                  |
| `jwt.secret-key`                                               | committed dev value              | HS256 signing key                                                                                                                     |

The two secrets are development values checked into the yaml and are currently identical. Move them to environment
variables before anything resembling a deployment.

## API overview

### Dashboard — `Authorization: Bearer <jwt>`

| Method | Path                                   | Purpose                                                                    |
|--------|----------------------------------------|----------------------------------------------------------------------------|
| POST   | `/v1/auth/signup`                      | Create merchant + owner user (no auth)                                     |
| POST   | `/v1/auth/login`                       | Get a JWT, valid 60 minutes (no auth)                                      |
| GET    | `/v1/merchant/profile`                 | Profile incl. settlement bank details                                      |
| PUT    | `/v1/merchant/profile`                 | Update business, PAN/GST and bank fields (only fields present are applied) |
| POST   | `/v1/merchant/kyc/submit`              | Activate the merchant once PAN and bank details are present                |
| POST   | `/v1/merchant/api-key`                 | Create a `LIVE`/`TEST` key; secret shown once                              |
| GET    | `/v1/merchant/api-key`                 | List keys                                                                  |
| DELETE | `/v1/merchant/api-key/keyId?apiKeyId=` | Revoke a key                                                               |
| POST   | `/v1/merchant/api-key/{keyId}/rotate`  | New secret; old one valid 24h                                              |
| POST   | `/v1/merchant/webhook`                 | Register a target URL; signing secret shown once                           |
| GET    | `/v1/merchant/webhook`                 | List configs                                                               |
| PUT    | `/v1/merchant/webhook/{id}`            | Update URL, event list, enabled                                            |
| DELETE | `/v1/merchant/webhook/{id}`            | Remove config                                                              |
| GET    | `/v1/merchant/dlq`                     | Dead webhook deliveries                                                    |
| POST   | `/v1/merchant/dlq/{id}/replay`         | Re-queue a dead delivery                                                   |

### Merchant server — `Authorization: Basic base64(keyId:keySecret)`

| Method | Path                        | Purpose                                   |
|--------|-----------------------------|-------------------------------------------|
| POST   | `/v1/orders`                | Create an order (amount in minor units)   |
| GET    | `/v1/orders/{id}`           | Fetch an order                            |
| POST   | `/v1/orders/{id}/cancel`    | Cancel an unpaid order                    |
| GET    | `/v1/orders/{id}/payments`  | Payment attempts on an order              |
| POST   | `/v1/payments`              | Initiate a payment; returns `AUTHORIZING` |
| PUT    | `/v1/payments/{id}/capture` | Capture an authorized payment             |
| POST   | `/v1/vault/tokenize`        | Swap a card number for a token            |

### Open

| Method | Path                                      | Purpose                                                  |
|--------|-------------------------------------------|----------------------------------------------------------|
| POST   | `/webhook/success`                        | Local webhook receiver for testing; logs and returns 200 |
| GET    | `/actuator/health` · `/info` · `/metrics` | Actuator                                                 |

### Headers that carry meaning

| Header                                        | Direction        | Meaning                                                       |
|-----------------------------------------------|------------------|---------------------------------------------------------------|
| `X-Idempotency-Key`                           | request          | Names a POST/PUT/PATCH; a retry replays the first response    |
| `X-Idempotent-Replay: true`                   | response         | Served from the idempotency cache; handler did not run        |
| `X-RateLimit-Limit` / `X-RateLimit-Remaining` | response         | Per-key quota and what is left this minute                    |
| `Retry-After`                                 | response         | Seconds to wait; sent with `429` and `503`                    |
| `X-Signature`                                 | outgoing webhook | Hex HMAC-SHA256 of the body, keyed with that webhook's secret |

Errors are always `{ errorCode, errorDescription, timestamp, fieldErrors? }`.

## End-to-end walkthrough

Raise the rate limit first (see Configuration), start the app, then paste these in order. `jq` is used to pull ids out
of responses.

```bash
BASE=http://localhost:8080

# 1. Sign up and log in
curl -s $BASE/v1/auth/signup -H 'Content-Type: application/json' -d '{
  "name":"Acme","email":"owner@acme.test","password":"password123",
  "businessName":"Acme Stores","businessType":"COMPANY"}'

JWT=$(curl -s $BASE/v1/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"owner@acme.test","password":"password123"}' | jq -r .accessToken)

# 2. Fill in PAN and bank details, then submit KYC (moves the merchant to ACTIVE)
curl -s -X PUT $BASE/v1/merchant/profile -H "Authorization: Bearer $JWT" -H 'Content-Type: application/json' -d '{
  "panId":"ABCDE1234F","settlementBankAccount":"123456789012",
  "settlementBankIfsc":"HDFC0001234","settlementBankAccountHolderName":"Acme Stores Pvt Ltd"}'

curl -s -X POST $BASE/v1/merchant/kyc/submit -H "Authorization: Bearer $JWT"

# 3. Create an API key (the secret is shown only here)
KEY=$(curl -s $BASE/v1/merchant/api-key -H "Authorization: Bearer $JWT" \
  -H 'Content-Type: application/json' -d '{"environment":"TEST"}')
KEY_ID=$(echo $KEY | jq -r .keyId); KEY_SECRET=$(echo $KEY | jq -r .keySecret)

# 4. Register a webhook pointing at the built-in test receiver
curl -s $BASE/v1/merchant/webhook -H "Authorization: Bearer $JWT" -H 'Content-Type: application/json' \
  -d '{"targetUrl":"http://localhost:8080/webhook/success","eventTypes":"ALL"}'

# 5. From the "merchant server": create an order for ₹1,000.00
ORDER_ID=$(curl -s $BASE/v1/orders -u "$KEY_ID:$KEY_SECRET" \
  -H 'Content-Type: application/json' -H "X-Idempotency-Key: order-$(date +%s)" -d '{
  "amount":{"amountUnits":100000,"currency":"INR"},"receipt":"INV-001",
  "customerDetails":{"name":"Test Customer","email":"customer@example.com"}}' | jq -r .id)

# 6. Tokenise a card (CVV is validated and discarded)
TOKEN=$(curl -s $BASE/v1/vault/tokenize -u "$KEY_ID:$KEY_SECRET" -H 'Content-Type: application/json' -d '{
  "pan":"4111111111111111","cvv":"123","expiryMonth":12,"expiryYear":2030,
  "cardHolderName":"Test Customer"}' | jq -r .token)

# 7. Pay — the response says AUTHORIZING; the bank answers later
curl -s $BASE/v1/payments -u "$KEY_ID:$KEY_SECRET" \
  -H 'Content-Type: application/json' -H "X-Idempotency-Key: pay-$(date +%s)" \
  -d "{\"orderId\":\"$ORDER_ID\",\"method\":\"CARD\",\"methodDetails\":{\"token\":\"$TOKEN\"}}"

# 8. Watch the simulator move it: AUTHORIZING → AUTHORIZED → CAPTURED (a few seconds)
curl -s $BASE/v1/orders/$ORDER_ID/payments -u "$KEY_ID:$KEY_SECRET" | jq '.[].status'

# 9. The outbox relays PAYMENT_STATUS_CHANGED to Kafka; the webhook lands on /webhook/success
#    (see the app log). Anything that died after seven attempts shows up here:
curl -s $BASE/v1/merchant/dlq -H "Authorization: Bearer $JWT"
```

Settlement runs at 23:00 Asia/Kolkata (`SettlementEngine`, cron `0 0 23 * * *`). To run it on demand, temporarily change
that cron expression, or call `SettlementEngine.run()` from a test. A second run should find nothing to settle: the
first marks every included payment `SETTLED`.

## Test data and simulators

The processors are stubs that react to fixed inputs; everything else returns `Pending` and is resolved by the simulator.

| Rail        | Input                                                                                                    | Result          |
|-------------|----------------------------------------------------------------------------------------------------------|-----------------|
| Card        | PAN `4000000000000069`                                                                                   | `card_expired`  |
| Card        | PAN `40000000000000002` (as coded — 17 digits, fails the vault's Luhn check, so unreachable in practice) | `card_declined` |
| Net banking | `methodDetails.bank = "BANK_CODE_FAIL"`                                                                  | `BANK_REJECTED` |
| UPI         | `methodDetails.vpa = "fail@okaxis"`                                                                      | `UPI_REJECTED`  |

`BankCallbackSimulator` sweeps `AUTHORIZING` payments every `poll-interval-ms`, waits out a per-method random delay, and
resolves them by `chaos-mode`:

| Mode                  | Behaviour                                                |
|-----------------------|----------------------------------------------------------|
| `NORMAL`              | Random outcome weighted by the per-method `success-rate` |
| `SUCCESS` / `FAILURE` | Every payment approves / declines                        |
| `TIMEOUT`             | No callback ever arrives — payments stay `AUTHORIZING`   |
| `SLOW`                | Doubles the delay                                        |

`BankSettlementCallbackSimulator` confirms every `TRANSFER_PENDING` settlement with a fake UTR every 5s.

## Project structure

```
com.project.payment_gateway
├── common       BaseEntity (auditing), Money, enums, exceptions + GlobalExceptionHandler,
│                IdempotencyFilter + Redis store, four rate limiters, AES config, Kafka properties
├── merchant     signup/login/JWT, API keys + cache, security filter chains, MerchantContext,
│                profile + KYC, customers, webhook configs
│   └── api      MerchantLookupService — the only entry point other modules may use
├── payment      orders, payments, state machine + transition log, adapters and stub processors,
│                bank-callback simulator, outbox publisher + poller
│   └── api      PaymentLookupService — the only entry point other modules may use
├── vault        tokenisation, envelope encryption, card tokens
└── operations   Kafka consumer, webhook retry queue + delivery + DLQ, settlement engine
```

Dependencies point inward: everything may use `common`; `payment` calls `merchant` and `vault`; `operations` reaches
`merchant` and `payment` only through their `api` packages and never touches another module's repositories. `payment`
never calls `operations` — events cross that boundary only through Kafka.

## Design notes

- **Idempotency.** The filter claims `merchantId:METHOD:path:key` in Redis with `SETNX`, buffers the response, caches
  2xx bodies for 24h, and replays them byte-for-byte on a repeat. A failing request releases the claim. If Redis is down
  the claim fails closed (`503`) — better than a double charge.
- **Two security chains.** `/v1/auth`, `/v1/merchant`, `/v1/admin` and actuator use a JWT chain; orders, payments and
  vault use an API-key chain. A path matching neither is not filtered at all, so matcher typos make endpoints public
  rather than unreachable.
- **Vault.** Each card is encrypted with a fresh AES-GCM key; that key is encrypted with `vault.master-key`. The PAN is
  decrypted only in memory at charge time. BIN and last four are stored in clear on purpose.
- **State machine.** One immutable `(status, event) → status` map. Nothing assigns `payment.status` directly; every
  transition is checked and written to `payment_transition_log`.
- **Outbox.** Events are rows written in the business transaction and relayed by a poller using
  `FOR UPDATE SKIP LOCKED`, inside a transaction so the locks actually hold. Kafka messages are keyed by `merchantId`,
  so one merchant's events stay ordered.
- **Webhooks.** The consumer signs the payload per target with HMAC-SHA256 using that config's secret (encrypted, not
  hashed — it has to be recoverable to sign). Delivery is scheduled in a Redis sorted set by due time; claiming due
  events is one Lua script so two schedulers cannot take the same one. Retries follow 1m · 5m · 30m · 1h · 6h · 12h ·
  1d, then the event is `DEAD` and parked in `dlq_event`, from where it can be replayed. A reconciler re-seeds Redis
  from Postgres every 10s.
- **Settlement.** Per merchant, in one transaction: lock captured unsettled payments, compute gross → fee (2%) → GST
  (18% of fee) → net, record the settlement and its payment links, initiate the transfer, then move the payments to
  `SETTLED` with `settledAt`. That mark is what makes a second run a no-op. If the bank refuses to register the
  transfer, the settlement is `FAILED` and the payments stay unsettled for the next run.
- **Fail open vs fail closed.** Rate limiters allow the request if Redis is unreachable; the idempotency store rejects
  it. Same dependency, opposite policy, chosen by blast radius.