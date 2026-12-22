package com.searchsphere.events;

import java.time.Instant;

// The JSON message in Kafka. It says which product changed, not the new data, so consumers read the
// current product. Adding fields is safe because readers ignore unknown ones; raise schemaVersion
// only for a change that existing readers could not handle.
public record ProductEvent(int schemaVersion, long eventId, String type, long productId, long version,
        Instant occurredAt) {

    public static final int SCHEMA_VERSION = 1;
}
