package com.example.cqrs.domain.order.commands;

import com.example.cqrs.domain.order.OrderCommand;

/** Intent: close a shipped order. */
public record CompleteOrder(String orderId) implements OrderCommand {
}
