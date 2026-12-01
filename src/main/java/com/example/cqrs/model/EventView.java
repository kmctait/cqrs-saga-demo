package com.example.cqrs.model;

import com.example.cqrs.core.DomainEvent;
import com.example.cqrs.core.EventStore;
import com.example.cqrs.domain.order.Order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** A fact from the event store, formatted for the dashboard timeline. */
public record EventView(
        long position,
        String aggregateId,
        long version,
        String type,
        UUID eventId,
        Instant occurredAt,
        String summary) {

    public static EventView from(EventStore.StoredEvent stored) {
        DomainEvent event = stored.event();
        return new EventView(
                stored.globalPosition(),
                stored.aggregateId(),
                stored.version(),
                event.getClass().getSimpleName(),
                event.eventId(),
                event.occurredAt(),
                describe(event));
    }

    private static String describe(DomainEvent event) {
        if (event instanceof Order.Events.OrderPlaced placed) {
            return "Order placed by " + placed.customerName()
                    + " · " + placed.lines().size() + " line(s) · " + money(placed.total());
        }
        if (event instanceof Order.Events.OrderConfirmed) {
            return "Order confirmed and ready to ship";
        }
        if (event instanceof Order.Events.OrderShipped shipped) {
            return "Shipped with tracking " + shipped.trackingNumber();
        }
        if (event instanceof Order.Events.OrderCompleted) {
            return "Order completed";
        }
        if (event instanceof Order.Events.OrderCancelled cancelled) {
            return "Order cancelled: " + cancelled.reason();
        }
        return event.getClass().getSimpleName();
    }

    private static String money(BigDecimal value) {
        return "$" + value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }
}
