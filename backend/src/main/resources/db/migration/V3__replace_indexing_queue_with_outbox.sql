-- Product events waiting to be published to Kafka, written in the same transaction as the change.
CREATE TABLE outbox_events (
    id          bigint       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    type        varchar(50)  NOT NULL,
    product_id  bigint       NOT NULL,
    version     bigint       NOT NULL,
    occurred_at timestamptz  NOT NULL DEFAULT now()
);

-- Messages the indexing consumer gave up on, copied from the dead-letter topic so they can be
-- inspected and retried. The unique key ignores a message that is delivered twice.
CREATE TABLE dead_letters (
    id              bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    topic_partition int         NOT NULL,
    topic_offset    bigint      NOT NULL,
    failed_at       timestamptz NOT NULL,
    product_id      bigint,
    payload         text,
    error           text,
    UNIQUE (topic_partition, topic_offset, failed_at)
);

-- Anything still waiting here is found again by the index check that runs after startup.
DROP TABLE index_tasks;
