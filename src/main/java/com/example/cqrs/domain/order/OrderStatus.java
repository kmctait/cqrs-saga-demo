package com.example.cqrs.domain.order;

/** Lifecycle of the write-side Order aggregate. */
public enum OrderStatus {
    PENDING,
    CONFIRMED,
    SHIPPED,
    COMPLETED,
    CANCELLED
}
