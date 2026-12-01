package com.example.cqrs.model;

import java.time.Instant;
import java.util.UUID;

/** Result of sending one command through the command bus. */
public record CommandResult(
        UUID commandId,
        String commandType,
        String aggregateId,
        boolean accepted,
        long durationMs,
        Instant occurredAt,
        String message) {
}
