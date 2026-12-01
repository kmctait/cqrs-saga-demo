package com.example.cqrs.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Base class for event-sourced aggregates. State is rebuilt by replaying
 * events through {@link #when(DomainEvent)}; new events are buffered until the
 * repository saves them.
 */
public abstract class AggregateRoot {

    private final List<DomainEvent> uncommitted = new ArrayList<>();
    private long version;

    public abstract String id();

    protected abstract void when(DomainEvent event);

    /** Applies an event and records it as an uncommitted change. */
    protected final void raise(DomainEvent event) {
        when(event);
        uncommitted.add(event);
    }

    /** Applies a historical event without recording it as a new change. */
    public final void replay(DomainEvent event) {
        when(event);
    }

    public final List<DomainEvent> uncommittedEvents() {
        return List.copyOf(uncommitted);
    }

    public final long version() {
        return version;
    }

    public final void markCommitted() {
        version += uncommitted.size();
        uncommitted.clear();
    }

    public final void restoreVersion(long version) {
        this.version = version;
    }
}
