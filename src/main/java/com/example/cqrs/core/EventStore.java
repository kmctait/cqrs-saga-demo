package com.example.cqrs.core;

import java.util.List;

/**
 * Append-only event store. Each aggregate has its own stream and a version that
 * is used for optimistic concurrency control.
 */
public interface EventStore {

    List<StoredEvent> readStream(String aggregateId);

    List<StoredEvent> readAll();

    /**
     * Appends events to a stream.
     *
     * @param expectedVersion version the caller believes the stream is at
     *                        (0 for a new stream)
     * @return the new stream version
     * @throws OptimisticConcurrencyException if another writer got there first
     */
    long append(String aggregateId, long expectedVersion, List<DomainEvent> events);

    record StoredEvent(long globalPosition, String aggregateId, long version, DomainEvent event) {
    }
}
