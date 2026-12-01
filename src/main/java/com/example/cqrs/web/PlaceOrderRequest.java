package com.example.cqrs.web;

import com.example.cqrs.domain.order.OrderLine;
import com.example.cqrs.domain.order.commands.PlaceOrder;

import java.util.List;
import java.util.UUID;

/** HTTP request for the PlaceOrder command. */
public record PlaceOrderRequest(
        String orderId,
        String customerId,
        String customerName,
        List<LineItemRequest> lines) {

    public PlaceOrder toCommand() {
        String id = orderId == null || orderId.isBlank()
                ? UUID.randomUUID().toString()
                : orderId;
        List<OrderLine> orderLines = lines == null
                ? List.of()
                : lines.stream().map(LineItemRequest::toLine).toList();
        return new PlaceOrder(id, customerId, customerName, orderLines);
    }

    public record LineItemRequest(
            String sku,
            String description,
            Integer quantity,
            java.math.BigDecimal unitPrice) {

        public OrderLine toLine() {
            return new OrderLine(sku, description,
                    quantity == null ? 0 : quantity,
                    unitPrice == null ? java.math.BigDecimal.ZERO : unitPrice);
        }
    }
}
