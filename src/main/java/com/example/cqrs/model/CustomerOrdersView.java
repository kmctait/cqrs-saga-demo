package com.example.cqrs.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * A second read model: orders indexed by customer. It answers a different
 * question from {@link OrderView}, which is exactly what CQRS lets us optimize
 * independently.
 */
public record CustomerOrdersView(
        String customerId,
        String customerName,
        int orderCount,
        BigDecimal lifetimeValue,
        List<CustomerOrderSummary> orders) {
}
