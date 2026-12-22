# How products reach the search index

PostgreSQL is the source of truth. Solr holds a copy that is updated through Kafka.

```
Product saved ─┬─ products row (version + 1) ┐ one transaction
               └─ outbox_events row          ┘
                        │ publisher, twice a second
                        ▼
              Kafka: product-changes ──► indexing consumer ──► Solr
                                               │ gave up
                                               ▼
                       Kafka: product-changes.dead-letters ──► dead_letters table
```

## Why an outbox as well as Kafka?

A product and a Kafka message cannot be saved in one transaction. If the app sent the
message itself and Kafka failed, the change would never reach search. So the event is saved
with the product, and removed only after Kafka confirms it. This is the transactional
outbox pattern.

## Messages

The key is the product id. The value is JSON:

```json
{"schemaVersion": 1, "eventId": 12, "type": "ProductUpdated", "productId": 7, "version": 3,
 "occurredAt": "2026-12-22T17:14:20Z"}
```

Types are `ProductCreated`, `ProductUpdated` and `ProductDeleted`.

**Decision: messages say what changed, not the new data.** The consumer reads the current
product from PostgreSQL. A repeated or late message can then never bring back old data or a
deleted product. The cost is one database read per message, and that a consumer outside this
app would have to ask the API for the details. Including the data would suit many
independent consumers better, but would need strict ordering rules.

**Changing the format:** adding fields is safe, because readers ignore unknown ones. Raise
`schemaVersion` only for a change existing readers could not handle.

## Ordering and duplicates

- `product-changes` has three partitions, read by three consumer threads. Kafka keeps order
  only within a partition, and the key puts all changes to one product in the same one.
  Changes to different products may be handled in any order, which does not matter here.
- Messages can arrive more than once (at-least-once delivery). That is safe: the consumer
  copies the current state, and Solr skips a version it already has.
- A rebuild uses the same version numbers but always overwrites, so schema changes apply.

## What happens when something fails

| Failure | What happens | What to do |
|---|---|---|
| Kafka is down | Saving, browsing and searching work. Events wait in the outbox and are tried every 5 seconds | Start Kafka |
| Solr is down | Saving and browsing work. The consumer waits at the current message and tries every 5 seconds, without limit | Start Solr |
| The backend stops | Events are in PostgreSQL or Kafka. The consumer continues after its last confirmed message | Start the backend |
| Solr rejects one product, or a message is unreadable | After 3 attempts the message becomes a dead letter and the others continue | Fix the product (which sends a new event), or use Retry or Discard on the Indexing page |
| The index differs for any other reason | A check after startup and every hour repairs missing, outdated and leftover products, directly without Kafka | Nothing, or use Check index |
| The Solr schema changed | | Restart Solr and use Rebuild index |

If two people save the same product at the same moment, the second gets a 409 error and can
try again.

## Measurements, 22 December 2026

Everything in Docker on a MacBook Air M4, one run of each test:

| Test | Result |
|---|---|
| Edit to searchable, 6 edits | 0.1 to 1.6 s |
| Kafka stopped, product edited, Kafka started | Searchable 11.1 s after the start |
| Solr stopped, product edited, Solr started | Searchable 4.3 s after the start |
| Backend stopped abruptly after an edit, then started | Searchable after 7.7 s, all messages done after 8.4 s |

The last test first took over 40 seconds, because Kafka waits 45 seconds by default before it
treats a vanished consumer as gone. `session.timeout.ms` is now 10 seconds.

## Seeing and controlling it

- **Indexing page**, http://localhost:3000/admin/indexing: unpublished events, consumer lag
  (published but not indexed yet), dead letters, and buttons for the actions below.
- **Kafka UI**, http://localhost:8082: topics, messages and consumer groups. Read-only.

| Endpoint | Purpose |
|---|---|
| `GET /api/admin/indexing` | Current status |
| `POST /api/admin/dead-letters/retry` | Send new events for all dead letters with a known product |
| `DELETE /api/admin/dead-letters/{id}` | Discard a dead letter |
| `POST /api/admin/reconcile` | Compare the index with the database now |
| `POST /api/admin/reindex` | Rebuild every document |

## Limits

- One Kafka server with one copy of each message. Production uses at least three.
- The consumer runs inside the backend. It could become a separate service later.
- Kafka deletes messages after 7 days by default. If the consumer were off for longer, the
  check after startup would repair the index.
- The check loads every product id and version into memory. That is fine for thousands of
  products, but not for many millions.
- These endpoints have no login yet.
