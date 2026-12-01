package com.example.cqrs.core;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Synchronous in-process event bus. In production this would be a durable
 * broker plus an outbox, so that publishing cannot silently fail.
 */
public final class EventBus {

    private final List<Consumer<DomainEvent>> subscribers = new CopyOnWriteArrayList<>();
    private final Consumer<String> errorHandler;

    public EventBus() {
        this(message -> System.err.println("[event-bus] " + message));
    }

    public EventBus(Consumer<String> errorHandler) {
        this.errorHandler = errorHandler;
    }

    public void subscribe(Consumer<DomainEvent> subscriber) {
        subscribers.add(subscriber);
    }

    public void publish(DomainEvent event) {
        for (Consumer<DomainEvent> subscriber : subscribers) {
            try {
                subscriber.accept(event);
            } catch (RuntimeException failure) {
                // One broken consumer must not break the write side or the
                // other consumers. The saga handles its own failures.
                errorHandler.accept("Subscriber failed for "
                        + event.getClass().getSimpleName() + ": " + failure.getMessage());
            }
        }
    }
}
