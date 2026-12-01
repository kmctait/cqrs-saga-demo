package com.example.cqrs.write;

import com.example.cqrs.core.EventSourcedRepository;
import com.example.cqrs.domain.order.Order;
import com.example.cqrs.domain.order.commands.CancelOrder;
import com.example.cqrs.domain.order.commands.CompleteOrder;
import com.example.cqrs.domain.order.commands.ConfirmOrder;
import com.example.cqrs.domain.order.commands.PlaceOrder;
import com.example.cqrs.domain.order.commands.ShipOrder;
import org.springframework.stereotype.Component;

/**
 * Write model: each handler loads the aggregate, invokes one intent-revealing
 * business method, and saves the resulting events. There is no query logic
 * here.
 */
@Component
public class OrderCommandHandler {

    private final EventSourcedRepository<Order> repository;

    public OrderCommandHandler(EventSourcedRepository<Order> repository) {
        this.repository = repository;
    }

    public void place(PlaceOrder command) {
        Order order = repository.load(command.orderId());
        order.place(command.customerId(), command.customerName(), command.lines());
        repository.save(order);
    }

    public void confirm(ConfirmOrder command) {
        Order order = load(command.orderId());
        order.confirm();
        repository.save(order);
    }

    public void ship(ShipOrder command) {
        Order order = load(command.orderId());
        order.ship(command.trackingNumber());
        repository.save(order);
    }

    public void complete(CompleteOrder command) {
        Order order = load(command.orderId());
        order.complete();
        repository.save(order);
    }

    public void cancel(CancelOrder command) {
        Order order = load(command.orderId());
        order.cancel(command.reason());
        repository.save(order);
    }

    private Order load(String orderId) {
        Order order = repository.load(orderId);
        if (order.status() == null) {
            throw new OrderNotFoundException(orderId);
        }
        return order;
    }
}
