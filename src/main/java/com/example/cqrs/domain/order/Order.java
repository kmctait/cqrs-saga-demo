package com.example.cqrs.domain.order;

import com.example.cqrs.core.DomainEvent;
import com.example.cqrs.core.DomainException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Event-sourced write model. Every state change is expressed as a domain event
 * and applied through {@link #when(DomainEvent)}. Replaying the same events
 * always produces the same aggregate state.
 */
public final class Order extends com.example.cqrs.core.AggregateRoot {

    private final String id;
    private String customerId;
    private String customerName;
    private OrderStatus status;
    private List<OrderLine> lines = List.of();
    private BigDecimal total = BigDecimal.ZERO;
    private String trackingNumber;
    private String cancellationReason;

    public Order(String id) {
        this.id = id;
    }

    @Override
    public String id() {
        return id;
    }

    /** Business command: place a brand-new order. */
    public void place(String customerId, String customerName, List<OrderLine> requestedLines) {
        if (status != null) {
            throw new DomainException("Order " + id + " already exists");
        }
        if (customerId == null || customerId.isBlank()) {
            throw new DomainException("A customer id is required");
        }
        if (customerName == null || customerName.isBlank()) {
            throw new DomainException("A customer name is required");
        }
        if (requestedLines == null || requestedLines.isEmpty()) {
            throw new DomainException("An order needs at least one line item");
        }

        List<OrderLine> copy = new ArrayList<>(requestedLines);
        BigDecimal orderTotal = copy.stream()
                .map(OrderLine::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, java.math.RoundingMode.HALF_UP);
        if (orderTotal.signum() <= 0) {
            throw new DomainException("An order total must be greater than zero");
        }

        raise(new Events.OrderPlaced(
                java.util.UUID.randomUUID(),
                java.time.Instant.now(),
                id,
                customerId,
                customerName,
                List.copyOf(copy),
                orderTotal));
    }

    /** Business command: confirm the order (payment accepted). */
    public void confirm() {
        requireStatus(OrderStatus.PENDING, "only a pending order can be confirmed");
        raise(new Events.OrderConfirmed(
                java.util.UUID.randomUUID(),
                java.time.Instant.now(),
                id));
    }

    /** Business command: ship a confirmed order. */
    public void ship(String trackingNumber) {
        requireStatus(OrderStatus.CONFIRMED, "only a confirmed order can be shipped");
        if (trackingNumber == null || trackingNumber.isBlank()) {
            throw new DomainException("A tracking number is required");
        }
        raise(new Events.OrderShipped(
                java.util.UUID.randomUUID(),
                java.time.Instant.now(),
                id,
                trackingNumber));
    }

    /** Business command: mark a shipped order as completed. */
    public void complete() {
        requireStatus(OrderStatus.SHIPPED, "only a shipped order can be completed");
        raise(new Events.OrderCompleted(
                java.util.UUID.randomUUID(),
                java.time.Instant.now(),
                id));
    }

    /** Business command: cancel an order before it ships. */
    public void cancel(String reason) {
        if (status == null) {
            throw new DomainException("Order " + id + " does not exist");
        }
        if (status == OrderStatus.SHIPPED || status == OrderStatus.COMPLETED) {
            throw new DomainException("A shipped or completed order cannot be cancelled");
        }
        if (status == OrderStatus.CANCELLED) {
            throw new DomainException("Order " + id + " is already cancelled");
        }
        if (reason == null || reason.isBlank()) {
            throw new DomainException("A cancellation reason is required");
        }
        raise(new Events.OrderCancelled(
                java.util.UUID.randomUUID(),
                java.time.Instant.now(),
                id,
                reason));
    }

    private void requireStatus(OrderStatus expected, String message) {
        if (status != expected) {
            throw new DomainException("Order " + id + " is " + status + "; " + message);
        }
    }

    @Override
    protected void when(DomainEvent event) {
        if (event instanceof Events.OrderPlaced placed) {
            customerId = placed.customerId();
            customerName = placed.customerName();
            lines = placed.lines();
            total = placed.total();
            status = OrderStatus.PENDING;
        } else if (event instanceof Events.OrderConfirmed) {
            status = OrderStatus.CONFIRMED;
        } else if (event instanceof Events.OrderShipped shipped) {
            status = OrderStatus.SHIPPED;
            trackingNumber = shipped.trackingNumber();
        } else if (event instanceof Events.OrderCompleted) {
            status = OrderStatus.COMPLETED;
        } else if (event instanceof Events.OrderCancelled cancelled) {
            status = OrderStatus.CANCELLED;
            cancellationReason = cancelled.reason();
        }
    }

    public String customerId() {
        return customerId;
    }

    public String customerName() {
        return customerName;
    }

    public OrderStatus status() {
        return status;
    }

    public List<OrderLine> lines() {
        return lines;
    }

    public BigDecimal total() {
        return total;
    }

    public String trackingNumber() {
        return trackingNumber;
    }

    public String cancellationReason() {
        return cancellationReason;
    }

    /** Events owned by this aggregate, kept in one small namespace. */
    public static final class Events {

        private Events() {
        }

        public record OrderPlaced(
                java.util.UUID eventId,
                java.time.Instant occurredAt,
                String orderId,
                String customerId,
                String customerName,
                List<OrderLine> lines,
                BigDecimal total) implements DomainEvent {
            @Override
            public String aggregateId() {
                return orderId;
            }
        }

        public record OrderConfirmed(
                java.util.UUID eventId,
                java.time.Instant occurredAt,
                String orderId) implements DomainEvent {
            @Override
            public String aggregateId() {
                return orderId;
            }
        }

        public record OrderShipped(
                java.util.UUID eventId,
                java.time.Instant occurredAt,
                String orderId,
                String trackingNumber) implements DomainEvent {
            @Override
            public String aggregateId() {
                return orderId;
            }
        }

        public record OrderCompleted(
                java.util.UUID eventId,
                java.time.Instant occurredAt,
                String orderId) implements DomainEvent {
            @Override
            public String aggregateId() {
                return orderId;
            }
        }

        public record OrderCancelled(
                java.util.UUID eventId,
                java.time.Instant occurredAt,
                String orderId,
                String reason) implements DomainEvent {
            @Override
            public String aggregateId() {
                return orderId;
            }
        }
    }
}
