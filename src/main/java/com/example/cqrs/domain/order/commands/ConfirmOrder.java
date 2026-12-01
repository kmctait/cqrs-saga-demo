package com.example.cqrs.domain.order.commands;

import com.example.cqrs.domain.order.OrderCommand;

/** Intent: accept the order and make it ready to ship. */
public record ConfirmOrder(String orderId) implements OrderCommand {
}
