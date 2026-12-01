package com.example.cqrs.core;

/** Two writers tried to append to the same stream at the same version. */
public final class OptimisticConcurrencyException extends DomainException {

    public OptimisticConcurrencyException(String aggregateId, long expected, long actual) {
        super("Concurrency conflict on " + aggregateId
                + ": expected version " + expected + " but stream is at " + actual);
    }
}
