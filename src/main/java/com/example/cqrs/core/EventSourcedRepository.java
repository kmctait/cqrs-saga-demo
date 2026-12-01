package com.example.cqrs.core;

import java.util.List;
import java.util.function.Function;

/**
 * Loads an aggregate by replaying its stream and saves new events with
 * optimistic concurrency. Saved events are published to the read side.
 */
public final class EventSourcedRepository<T extends AggregateRoot> {

    private final EventStore store;
    private final EventBus bus;
    private final Function<String, T> factory;

    public EventSourcedRepository(EventStore store, EventBus bus, Function<String, T> factory) {
        this.store = store;
        this.bus = bus;
        this.factory = factory;
    }

    public T load(String aggregateId) {
        T aggregate = factory.apply(aggregateId);
        long version = 0;
        for (EventStore.StoredEvent stored : store.readStream(aggregateId)) {
            aggregate.replay(stored.event());
            version = stored.version();
        }
        aggregate.restoreVersion(version);
        return aggregate;
    }

    public void save(T aggregate) {
        List<DomainEvent> events = aggregate.uncommittedEvents();
        if (events.isEmpty()) {
            return;
        }
        store.append(aggregate.id(), aggregate.version(), events);
        aggregate.markCommitted();
        for (DomainEvent event : events) {
            bus.publish(event);
        }
    }
}
