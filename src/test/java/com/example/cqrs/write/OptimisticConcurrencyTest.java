package com.example.cqrs.write;

import com.example.cqrs.core.EventSourcedRepository;
import com.example.cqrs.core.InMemoryEventStore;
import com.example.cqrs.core.OptimisticConcurrencyException;
import com.example.cqrs.domain.order.Order;
import com.example.cqrs.domain.order.OrderLine;
import com.example.cqrs.domain.order.OrderStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OptimisticConcurrencyTest {

    @Test
    void aStaleWriterCannotAppendToTheSameStreamVersion() {
        InMemoryEventStore store = new InMemoryEventStore();
        EventSourcedRepository<Order> repository = new EventSourcedRepository<>(
                store, new com.example.cqrs.core.EventBus(), Order::new);

        Order created = new Order("order-1");
        created.place("c-1", "Ada", List.of(
                new OrderLine("SKU-1", "Keyboard", 1, new BigDecimal("10.00"))));
        repository.save(created);

        Order firstWriter = repository.load("order-1");
        Order staleWriter = repository.load("order-1");

        firstWriter.confirm();
        repository.save(firstWriter);

        staleWriter.confirm();
        OptimisticConcurrencyException conflict = assertThrows(
                OptimisticConcurrencyException.class,
                () -> repository.save(staleWriter));

        assertEquals(2, repository.load("order-1").version());
        assertEquals(OrderStatus.CONFIRMED, repository.load("order-1").status());
        assertEquals(2, store.readStream("order-1").size());
        org.junit.jupiter.api.Assertions.assertTrue(conflict.getMessage().contains("expected version 1"));
    }
}
