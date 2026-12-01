package com.example.cqrs.web;

import com.example.cqrs.domain.order.OrderStatus;
import com.example.cqrs.model.CustomerOrdersView;
import com.example.cqrs.model.OrderStats;
import com.example.cqrs.model.OrderView;
import com.example.cqrs.model.ReadModelStatus;
import com.example.cqrs.query.OrderQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Query endpoints. They only read from the materialized views and never touch
 * the event store or a command handler.
 */
@RestController
@RequestMapping("/api/queries")
public class QueryController {

    private final OrderQueryService queries;

    public QueryController(OrderQueryService queries) {
        this.queries = queries;
    }

    @GetMapping("/orders")
    public List<OrderView> orders(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) String customerId) {
        return queries.orders(status, customerId);
    }

    @GetMapping("/orders/{orderId}")
    public OrderView order(@PathVariable String orderId) {
        return queries.order(orderId);
    }

    @GetMapping("/customers/{customerId}/orders")
    public CustomerOrdersView customerOrders(@PathVariable String customerId) {
        return queries.customerOrders(customerId);
    }

    @GetMapping("/stats")
    public OrderStats stats() {
        return queries.stats();
    }

    @GetMapping("/read-model")
    public ReadModelStatus readModelStatus() {
        return queries.status();
    }
}
