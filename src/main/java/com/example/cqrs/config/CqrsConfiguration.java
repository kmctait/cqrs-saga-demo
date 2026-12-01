package com.example.cqrs.config;

import com.example.cqrs.core.CommandBus;
import com.example.cqrs.core.EventBus;
import com.example.cqrs.core.EventSourcedRepository;
import com.example.cqrs.core.InMemoryEventStore;
import com.example.cqrs.domain.order.Order;
import com.example.cqrs.domain.order.commands.CancelOrder;
import com.example.cqrs.domain.order.commands.CompleteOrder;
import com.example.cqrs.domain.order.commands.ConfirmOrder;
import com.example.cqrs.domain.order.commands.PlaceOrder;
import com.example.cqrs.domain.order.commands.ShipOrder;
import com.example.cqrs.read.OrderReadModel;
import com.example.cqrs.write.OrderCommandHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CqrsConfiguration {

    @Bean
    public InMemoryEventStore eventStore() {
        return new InMemoryEventStore();
    }

    @Bean
    public EventBus eventBus() {
        return new EventBus(message -> System.err.println("[event-bus] " + message));
    }

    @Bean
    public OrderReadModel orderReadModel() {
        return new OrderReadModel();
    }

    @Bean
    public EventSourcedRepository<Order> orderRepository(InMemoryEventStore store, EventBus bus) {
        return new EventSourcedRepository<>(store, bus, Order::new);
    }

    @Bean
    public CommandBus commandBus(OrderCommandHandler handler) {
        CommandBus bus = new CommandBus();
        bus.register(PlaceOrder.class, handler::place);
        bus.register(ConfirmOrder.class, handler::confirm);
        bus.register(ShipOrder.class, handler::ship);
        bus.register(CompleteOrder.class, handler::complete);
        bus.register(CancelOrder.class, handler::cancel);
        return bus;
    }
}
