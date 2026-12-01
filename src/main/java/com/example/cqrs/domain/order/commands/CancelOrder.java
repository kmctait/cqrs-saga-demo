package com.example.cqrs.domain.order.commands;

import com.example.cqrs.domain.order.OrderCommand;

/** Intent: cancel an order before it ships. */
public record CancelOrder(String orderId, String reason) implements OrderCommand {
}
