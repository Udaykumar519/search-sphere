# How products reach the search index

PostgreSQL is the source of truth. Solr holds a copy that is updated in the background.

```
Product saved ─┬─ products row (version + 1)   ┐ one transaction
               └─ index_tasks row              ┘
                        │  every second
                        ▼
                  indexing job ──► Solr
```

## Why not write to both directly?

A product and its Solr document cannot be saved in one transaction. If the app wrote to
both and Solr failed, search would stay wrong and nothing would remember to fix it. So the
product and an `index_tasks` row are saved together, and the row is deleted only after Solr
accepts the update. This is the transactional outbox pattern.

An update can therefore be sent more than once (at-least-once delivery). That is safe:
each product has a version, and Solr skips a document unless its version is higher than the
one it has.

## Expected delay

Normally one to two seconds: up to one second until the job runs, and up to one second
until Solr shows the change. While Solr is down, saving products still works and search
catches up afterwards.

Measured on 22 December 2026, everything in Docker on a MacBook Air M4:

- Eight edits, one at a time: searchable after 1.3 to 2.0 seconds.
- Outage test: with Solr stopped, saving and browsing worked and search returned 503. The
  edit made meanwhile was searchable 5.4 seconds after Solr was started again, with no
  manual step.

## What happens when something fails

| Failure | What happens | What to do |
|---|---|---|
| Solr is down | Every update stays queued and is tried again every 5 seconds, without limit | Start Solr |
| Solr rejects one product | The others continue. It is retried after 2, 4, 8... seconds, at most 5 minutes apart, and marked failed after 10 attempts | Fix the product (which queues it again), or use Retry failed |
| The app stops while indexing | The task is still in the table and is sent again | Nothing |
| The index differs for any other reason | An hourly check compares versions, queues missing and outdated products, and removes leftovers | Nothing, or use Check index |
| The index is lost or the schema changed | The check after startup fills an empty index | After a schema change, use Rebuild index |

If two people save the same product at the same moment, the second gets a 409 error and can
try again.

## Seeing and controlling it

The website's Indexing page (http://localhost:3000/admin/indexing) shows this status and has
buttons for each action. The same through the API:

| Endpoint | Purpose |
|---|---|
| `GET /api/admin/indexing` | Waiting and failed updates, the longest wait, and recent errors |
| `POST /api/admin/indexing/retry` | Try failed updates again |
| `POST /api/admin/reconcile` | Compare the index with the database now |
| `POST /api/admin/reindex` | Rebuild every document |

Failures are also logged as `key=value` pairs, for example `productId=42 attempt=3`.

## Limits

- The check loads every product id and version into memory. That is fine for thousands of
  products, but not for many millions.
- Several app servers could run the job at once. Versions keep that correct, but they would
  repeat each other's work.
- These endpoints have no login yet.
