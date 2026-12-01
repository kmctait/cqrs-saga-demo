package com.example.cqrs.domain.order;

import com.example.cqrs.core.DomainException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderAggregateTest {

    @Test
    void placingAnOrderRaisesOneEventAndSetsInitialState() {
        Order order = new Order("o-1");
        order.place("c-1", "Ada", List.of(
                new OrderLine("SKU-1", "Keyboard", 2, new BigDecimal("10.00")),
                new OrderLine("SKU-2", "Cable", 1, new BigDecimal("2.50"))));

        assertEquals(OrderStatus.PENDING, order.status());
        assertEquals(new BigDecimal("22.50"), order.total());
        assertEquals(1, order.uncommittedEvents().size());
    }

    @Test
    void lifecycleMustFollowPendingConfirmedShippedCompleted() {
        Order order = placedOrder();

        assertThrows(DomainException.class, () -> order.ship("TRK-0"));
        order.confirm();
        assertEquals(OrderStatus.CONFIRMED, order.status());

        assertThrows(DomainException.class, order::complete);
        order.ship("TRK-1");
        assertEquals(OrderStatus.SHIPPED, order.status());

        order.complete();
        assertEquals(OrderStatus.COMPLETED, order.status());
        assertThrows(DomainException.class, () -> order.cancel("too late"));
    }

    @Test
    void cancellationIsRejectedAfterShipping() {
        Order order = placedOrder();
        order.confirm();
        order.ship("TRK-2");

        assertThrows(DomainException.class, () -> order.cancel("changed mind"));
        assertEquals(OrderStatus.SHIPPED, order.status());
    }

    @Test
    void emptyOrdersAreRejected() {
        Order order = new Order("o-2");
        assertThrows(DomainException.class, () -> order.place("c-1", "Ada", List.of()));
    }

    private Order placedOrder() {
        Order order = new Order("o-1");
        order.place("c-1", "Ada", List.of(
                new OrderLine("SKU-1", "Keyboard", 1, new BigDecimal("10.00"))));
        return order;
    }
}
