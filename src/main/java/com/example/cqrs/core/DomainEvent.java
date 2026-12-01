package com.example.cqrs.core;

import java.time.Instant;
import java.util.UUID;

/**
 * Something that happened in the domain. Events are immutable facts and are
 * the only way the read side learns about write-side changes.
 */
public interface DomainEvent {

    UUID eventId();

    Instant occurredAt();

    /** Identifier of the aggregate/stream this event belongs to. */
    String aggregateId();
}
