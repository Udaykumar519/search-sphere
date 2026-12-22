-- Goes up by one with every change, so an old update can be recognised.
ALTER TABLE products ADD COLUMN version bigint NOT NULL DEFAULT 1;

-- Products whose latest change is not in the search index yet (a transactional outbox).
-- One row per product: several quick edits need only one update, with the newest data.
-- No foreign key, because a deleted product must also be removed from the index.
CREATE TABLE index_tasks (
    product_id      bigint      PRIMARY KEY,
    version         bigint      NOT NULL,
    requested_at    timestamptz NOT NULL DEFAULT now(),
    attempts        int         NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    failed          boolean     NOT NULL DEFAULT false,
    last_error      text
);

CREATE INDEX idx_index_tasks_due ON index_tasks (next_attempt_at) WHERE NOT failed;
