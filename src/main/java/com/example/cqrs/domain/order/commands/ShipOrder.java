package com.example.cqrs.domain.order.commands;

import com.example.cqrs.domain.order.OrderCommand;

/** Intent: dispatch a confirmed order with a carrier tracking number. */
public record ShipOrder(String orderId, String trackingNumber) implements OrderCommand {
}
