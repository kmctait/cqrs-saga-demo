package com.example.cqrs.domain.order;

import java.math.BigDecimal;

/** A line on an order. Immutable because it is copied into events. */
public record OrderLine(String sku, String description, int quantity, BigDecimal unitPrice) {

    public OrderLine {
        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("sku must not be blank");
        }
        if (quantity < 1) {
            throw new IllegalArgumentException("quantity must be at least 1");
        }
        if (unitPrice == null || unitPrice.signum() < 0) {
            throw new IllegalArgumentException("unitPrice must be zero or positive");
        }
        description = description == null ? "" : description;
        unitPrice = unitPrice.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}
