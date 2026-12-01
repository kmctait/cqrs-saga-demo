package com.example.cqrs.model;

import com.example.cqrs.domain.order.OrderLine;
import com.example.cqrs.domain.order.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Read-model DTO. It is deliberately denormalized and contains no domain
 * behaviour: it is shaped for the dashboard and the query API.
 */
public record OrderView(
        String orderId,
        String customerId,
        String customerName,
        OrderStatus status,
        List<OrderLine> lines,
        int itemCount,
        BigDecimal total,
        String trackingNumber,
        String cancellationReason,
        Instant placedAt,
        Instant updatedAt) {

    public OrderView withStatus(OrderStatus nextStatus, Instant at) {
        return new OrderView(orderId, customerId, customerName, nextStatus, lines, itemCount,
                total, trackingNumber, cancellationReason, placedAt, at);
    }

    public OrderView shipped(String nextTrackingNumber, Instant at) {
        return new OrderView(orderId, customerId, customerName, OrderStatus.SHIPPED, lines, itemCount,
                total, nextTrackingNumber, cancellationReason, placedAt, at);
    }

    public OrderView cancelled(String reason, Instant at) {
        return new OrderView(orderId, customerId, customerName, OrderStatus.CANCELLED, lines, itemCount,
                total, trackingNumber, reason, placedAt, at);
    }
}
