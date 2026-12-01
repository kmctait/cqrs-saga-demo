package com.example.cqrs.model;

import java.time.Instant;

/** Health and lag information for the asynchronous projection. */
public record ReadModelStatus(
        boolean paused,
        boolean caughtUp,
        long processedEvents,
        long writeEvents,
        int pendingEvents,
        int projectedOrders,
        int projectedCustomers,
        Instant lastAppliedAt,
        String lastEventType,
        long projectionDelayMs) {
}
