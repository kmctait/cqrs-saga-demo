package com.example.cqrs.read;

import com.example.cqrs.core.DomainEvent;
import com.example.cqrs.domain.order.Order;
import com.example.cqrs.domain.order.OrderStatus;
import com.example.cqrs.model.CustomerOrderSummary;
import com.example.cqrs.model.CustomerOrdersView;
import com.example.cqrs.model.OrderStats;
import com.example.cqrs.model.OrderView;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Materialized read models. The projection writes here and queries read from
 * here. Nothing in this class calls a repository or changes write-side state.
 */
public final class OrderReadModel {

    private final Map<String, OrderView> ordersById = new ConcurrentHashMap<>();
    private final Map<String, Map<String, OrderView>> ordersByCustomer = new ConcurrentHashMap<>();

    public synchronized void apply(DomainEvent event) {
        String orderId = event.aggregateId();
        OrderView current = ordersById.get(orderId);

        if (event instanceof Order.Events.OrderPlaced placed) {
            if (current != null) {
                return;
            }
            OrderView view = new OrderView(
                    orderId,
                    placed.customerId(),
                    placed.customerName(),
                    OrderStatus.PENDING,
                    placed.lines(),
                    placed.lines().stream().mapToInt(line -> line.quantity()).sum(),
                    placed.total(),
                    null,
                    null,
                    placed.occurredAt(),
                    placed.occurredAt());
            index(view);
            return;
        }

        if (current == null) {
            // A projection should normally see OrderPlaced first. Ignoring an
            // event for an unknown order keeps the consumer tolerant of
            // duplicate or out-of-order delivery.
            return;
        }

        OrderView next = null;
        if (event instanceof Order.Events.OrderConfirmed confirmed) {
            next = current.withStatus(OrderStatus.CONFIRMED, confirmed.occurredAt());
        } else if (event instanceof Order.Events.OrderShipped shipped) {
            next = current.shipped(shipped.trackingNumber(), shipped.occurredAt());
        } else if (event instanceof Order.Events.OrderCompleted completed) {
            next = current.withStatus(OrderStatus.COMPLETED, completed.occurredAt());
        } else if (event instanceof Order.Events.OrderCancelled cancelled) {
            next = current.cancelled(cancelled.reason(), cancelled.occurredAt());
        }

        if (next != null) {
            index(next);
        }
    }

    private void index(OrderView view) {
        ordersById.put(view.orderId(), view);
        ordersByCustomer
                .computeIfAbsent(view.customerId(), key -> new ConcurrentHashMap<>())
                .put(view.orderId(), view);
    }

    public synchronized void reset() {
        ordersById.clear();
        ordersByCustomer.clear();
    }

    public Optional<OrderView> find(String orderId) {
        return Optional.ofNullable(ordersById.get(orderId));
    }

    public List<OrderView> orders(OrderStatus status, String customerId) {
        return ordersById.values().stream()
                .filter(view -> status == null || view.status() == status)
                .filter(view -> customerId == null || customerId.equals(view.customerId()))
                .sorted(Comparator.comparing(OrderView::placedAt).reversed())
                .toList();
    }

    public Optional<CustomerOrdersView> customer(String customerId) {
        Map<String, OrderView> indexed = ordersByCustomer.get(customerId);
        if (indexed == null || indexed.isEmpty()) {
            return Optional.empty();
        }
        List<OrderView> views = new ArrayList<>(indexed.values());
        views.sort(Comparator.comparing(OrderView::placedAt).reversed());

        BigDecimal lifetimeValue = views.stream()
                .filter(view -> view.status() != OrderStatus.CANCELLED)
                .map(OrderView::total)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<CustomerOrderSummary> summaries = views.stream()
                .map(view -> new CustomerOrderSummary(
                        view.orderId(),
                        view.status(),
                        view.itemCount(),
                        view.total(),
                        view.placedAt(),
                        view.updatedAt()))
                .toList();

        return Optional.of(new CustomerOrdersView(
                customerId,
                views.get(0).customerName(),
                views.size(),
                lifetimeValue,
                summaries));
    }

    public OrderStats stats() {
        List<OrderView> views = List.copyOf(ordersById.values());
        Map<String, Integer> byStatus = new LinkedHashMap<>();
        for (OrderStatus status : OrderStatus.values()) {
            byStatus.put(status.name(), 0);
        }

        BigDecimal gross = BigDecimal.ZERO;
        BigDecimal cancelled = BigDecimal.ZERO;
        int items = 0;
        for (OrderView view : views) {
            byStatus.merge(view.status().name(), 1, Integer::sum);
            items += view.itemCount();
            if (view.status() == OrderStatus.CANCELLED) {
                cancelled = cancelled.add(view.total());
            } else {
                gross = gross.add(view.total());
            }
        }

        return new OrderStats(
                views.size(),
                byStatus,
                gross,
                cancelled,
                ordersByCustomer.size(),
                items);
    }

    public int orderCount() {
        return ordersById.size();
    }

    public int customerCount() {
        return ordersByCustomer.size();
    }

    /** Used by tests and diagnostics. */
    public Map<String, OrderView> snapshot() {
        return Map.copyOf(ordersById);
    }
}
