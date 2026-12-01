package com.example.cqrs.domain.order.commands;

import com.example.cqrs.domain.order.OrderCommand;
import com.example.cqrs.domain.order.OrderLine;

import java.util.List;

/** Intent: create a new order for a customer. */
public record PlaceOrder(
        String orderId,
        String customerId,
        String customerName,
        List<OrderLine> lines) implements OrderCommand {
}
