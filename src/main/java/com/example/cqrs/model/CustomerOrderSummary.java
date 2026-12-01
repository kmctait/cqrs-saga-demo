package com.example.cqrs.model;

import com.example.cqrs.domain.order.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;

/** A small row in the customer-order materialized view. */
public record CustomerOrderSummary(
        String orderId,
        OrderStatus status,
        int itemCount,
        BigDecimal total,
        Instant placedAt,
        Instant updatedAt) {
}
