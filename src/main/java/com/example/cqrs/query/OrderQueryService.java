package com.example.cqrs.query;

import com.example.cqrs.domain.order.OrderStatus;
import com.example.cqrs.model.CustomerOrdersView;
import com.example.cqrs.model.OrderStats;
import com.example.cqrs.model.OrderView;
import com.example.cqrs.model.ReadModelStatus;
import com.example.cqrs.read.OrderProjection;
import org.springframework.stereotype.Service;

import java.util.List;

/** Query side: read-only access to the materialized views. */
@Service
public class OrderQueryService {

    private final OrderProjection projection;

    public OrderQueryService(OrderProjection projection) {
        this.projection = projection;
    }

    public List<OrderView> orders(OrderStatus status, String customerId) {
        return projection.readModel().orders(status, customerId);
    }

    public OrderView order(String orderId) {
        return projection.readModel().find(orderId)
                .orElseThrow(() -> new ReadModelMissException(
                        "Order " + orderId + " is not in the read model yet. "
                                + "The projection may still be catching up."));
    }

    public CustomerOrdersView customerOrders(String customerId) {
        return projection.readModel().customer(customerId)
                .orElseThrow(() -> new ReadModelMissException(
                        "No projected orders for customer " + customerId));
    }

    public OrderStats stats() {
        return projection.readModel().stats();
    }

    public ReadModelStatus status() {
        return projection.status();
    }
}
