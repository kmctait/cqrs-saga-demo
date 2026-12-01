package com.example.cqrs.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * In-memory event store for the demo. A real system would use a database,
 * Kafka, EventStoreDB, etc.
 */
public final class InMemoryEventStore implements EventStore {

    private final Map<String, List<StoredEvent>> streams = new LinkedHashMap<>();
    private final List<StoredEvent> global = new ArrayList<>();

    @Override
    public synchronized List<StoredEvent> readStream(String aggregateId) {
        return List.copyOf(streams.getOrDefault(aggregateId, List.of()));
    }

    @Override
    public synchronized List<StoredEvent> readAll() {
        return List.copyOf(global);
    }

    /** Clears every stream and the global log. Used by the demo reset button. */
    public synchronized void clear() {
        streams.clear();
        global.clear();
    }

    @Override
    public synchronized long append(String aggregateId, long expectedVersion, List<DomainEvent> events) {
        List<StoredEvent> stream = streams.computeIfAbsent(aggregateId, key -> new ArrayList<>());
        long currentVersion = stream.isEmpty() ? 0 : stream.get(stream.size() - 1).version();

        if (currentVersion != expectedVersion) {
            throw new OptimisticConcurrencyException(aggregateId, expectedVersion, currentVersion);
        }

        long version = currentVersion;
        for (DomainEvent event : events) {
            version++;
            StoredEvent stored = new StoredEvent(global.size() + 1L, aggregateId, version, event);
            stream.add(stored);
            global.add(stored);
        }
        return version;
    }
}
