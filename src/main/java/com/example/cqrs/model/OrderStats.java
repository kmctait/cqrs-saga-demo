package com.example.cqrs.model;

import java.math.BigDecimal;
import java.util.Map;

/** Aggregated query result built entirely from the read model. */
public record OrderStats(
        int totalOrders,
        Map<String, Integer> byStatus,
        BigDecimal grossRevenue,
        BigDecimal cancelledValue,
        int customerCount,
        int itemCount) {
}
