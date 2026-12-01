package com.example.cqrs.demo;

import com.example.cqrs.config.CqrsProperties;
import com.example.cqrs.core.EventSourcedRepository;
import com.example.cqrs.core.InMemoryEventStore;
import com.example.cqrs.core.OptimisticConcurrencyException;
import com.example.cqrs.domain.order.Order;
import com.example.cqrs.domain.order.OrderLine;
import com.example.cqrs.domain.order.OrderStatus;
import com.example.cqrs.domain.order.commands.CancelOrder;
import com.example.cqrs.domain.order.commands.CompleteOrder;
import com.example.cqrs.domain.order.commands.ConfirmOrder;
import com.example.cqrs.domain.order.commands.PlaceOrder;
import com.example.cqrs.domain.order.commands.ShipOrder;
import com.example.cqrs.model.OrderStats;
import com.example.cqrs.model.OrderView;
import com.example.cqrs.model.ReadModelStatus;
import com.example.cqrs.query.OrderQueryService;
import com.example.cqrs.read.OrderProjection;
import com.example.cqrs.write.CommandGateway;
import com.example.cqrs.write.CommandLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service for the dashboard. It exercises the same command and
 * query paths as a client would: commands go through the gateway, reads come
 * from the materialized views.
 */
@Service
public class DemoService {

    private static final Logger log = LoggerFactory.getLogger(DemoService.class);
    private static final Duration PROJECTION_WAIT = Duration.ofSeconds(10);

    private final CommandGateway gateway;
    private final OrderQueryService queries;
    private final OrderProjection projection;
    private final InMemoryEventStore eventStore;
    private final EventSourcedRepository<Order> repository;
    private final CommandLog commandLog;
    private final CqrsProperties properties;

    public DemoService(
            CommandGateway gateway,
            OrderQueryService queries,
            OrderProjection projection,
            InMemoryEventStore eventStore,
            EventSourcedRepository<Order> repository,
            CommandLog commandLog,
            CqrsProperties properties) {
        this.gateway = gateway;
        this.queries = queries;
        this.projection = projection;
        this.eventStore = eventStore;
        this.repository = repository;
        this.commandLog = commandLog;
        this.properties = properties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void seedOnStartup() {
        if (!properties.isSeedOnStartup() || !eventStore.readAll().isEmpty()) {
            return;
        }
        try {
            int count = seedSampleData().size();
            log.info("Seeded {} sample orders", count);
        } catch (RuntimeException failure) {
            log.warn("Could not seed sample orders: {}", failure.getMessage());
        }
    }

    /**
     * Creates one order in each interesting state so the dashboard has
     * something to show immediately. Safe to call repeatedly; every call adds
     * a fresh set of orders.
     */
    public List<OrderView> seedSampleData() {
        String pending = placeSample("C-1001", "Ada Lovelace",
                line("KB-01", "Mechanical keyboard", 2, "89.50"),
                line("CB-02", "USB-C cable", 1, "12.99"));

        String confirmed = placeSample("C-1002", "Grace Hopper",
                line("MN-27", "27-inch monitor", 1, "329.00"));
        gateway.dispatch(new ConfirmOrder(confirmed));

        String shipped = placeSample("C-1003", "Alan Turing",
                line("DK-01", "Standing desk", 1, "499.00"),
                line("LP-04", "Desk lamp", 1, "45.00"));
        gateway.dispatch(new ConfirmOrder(shipped));
        gateway.dispatch(new ShipOrder(shipped, "TRK-" + shortId(shipped)));

        String completed = placeSample("C-1004", "Katherine Johnson",
                line("NB-09", "Notebook", 3, "6.50"));
        gateway.dispatch(new ConfirmOrder(completed));
        gateway.dispatch(new ShipOrder(completed, "TRK-" + shortId(completed)));
        gateway.dispatch(new CompleteOrder(completed));

        String cancelled = placeSample("C-1005", "Margaret Hamilton",
                line("HD-03", "Noise-cancelling headphones", 1, "249.00"));
        gateway.dispatch(new CancelOrder(cancelled, "Duplicate order"));

        projection.awaitIdle(PROJECTION_WAIT);
        return queries.orders(null, null);
    }

    public DemoScenarioResult run(DemoScenario scenario) {
        return switch (scenario) {
            case FULL_LIFECYCLE -> fullLifecycle();
            case CANCELLATION -> cancellation();
            case STALE_READ -> staleRead();
            case OPTIMISTIC_CONFLICT -> optimisticConflict();
            case REBUILD_READ_MODEL -> rebuildReadModel();
        };
    }

    private DemoScenarioResult fullLifecycle() {
        String orderId = placeSample("C-2001", "Linus Torvalds",
                line("KB-11", "Split keyboard", 1, "159.00"),
                line("MS-12", "Wireless mouse", 1, "59.00"));
        gateway.dispatch(new ConfirmOrder(orderId));
        gateway.dispatch(new ShipOrder(orderId, "TRK-" + shortId(orderId)));
        gateway.dispatch(new CompleteOrder(orderId));

        projection.awaitIdle(PROJECTION_WAIT);
        OrderView view = queries.order(orderId);

        Map<String, Object> observations = new LinkedHashMap<>();
        observations.put("orderId", orderId);
        observations.put("finalStatus", view.status());
        observations.put("storedEvents", eventStore.readStream(orderId).size());
        observations.put("readModelOrder", view);

        String verdict = view.status() == OrderStatus.COMPLETED
                ? "Four commands produced four events. The query API returned the COMPLETED view after the asynchronous projection caught up."
                : "The read model did not reach COMPLETED as expected.";
        return new DemoScenarioResult(
                DemoScenario.FULL_LIFECYCLE.id(),
                DemoScenario.FULL_LIFECYCLE.label(),
                verdict,
                observations);
    }

    private DemoScenarioResult cancellation() {
        String orderId = placeSample("C-2002", "Barbara Liskov",
                line("TB-07", "External SSD", 1, "119.00"));
        gateway.dispatch(new ConfirmOrder(orderId));
        gateway.dispatch(new CancelOrder(orderId, "Customer changed their mind"));

        projection.awaitIdle(PROJECTION_WAIT);
        OrderView view = queries.order(orderId);

        Map<String, Object> observations = new LinkedHashMap<>();
        observations.put("orderId", orderId);
        observations.put("finalStatus", view.status());
        observations.put("cancellationReason", view.cancellationReason());
        observations.put("storedEvents", eventStore.readStream(orderId).size());
        observations.put("readModelOrder", view);

        String verdict = view.status() == OrderStatus.CANCELLED
                ? "OrderConfirmed and OrderCancelled were both stored. The read model reflects the cancellation reason."
                : "The order was not cancelled as expected.";
        return new DemoScenarioResult(
                DemoScenario.CANCELLATION.id(),
                DemoScenario.CANCELLATION.label(),
                verdict,
                observations);
    }

    private DemoScenarioResult staleRead() {
        projection.resume();
        projection.awaitIdle(PROJECTION_WAIT);
        projection.pause();

        try {
            int ordersBefore = queries.orders(null, null).size();
            String orderId = placeSample("C-2003", "Edsger Dijkstra",
                    line("SW-01", "Algorithm poster", 1, "24.00"));

            List<OrderView> whilePaused = queries.orders(null, null);
            boolean visibleWhilePaused = whilePaused.stream()
                    .anyMatch(view -> view.orderId().equals(orderId));
            ReadModelStatus pausedStatus = projection.status();

            projection.resume();
            boolean caughtUp = projection.awaitIdle(PROJECTION_WAIT);
            OrderView fresh = queries.order(orderId);

            Map<String, Object> observations = new LinkedHashMap<>();
            observations.put("orderId", orderId);
            observations.put("ordersBefore", ordersBefore);
            observations.put("ordersWhilePaused", whilePaused.size());
            observations.put("visibleWhilePaused", visibleWhilePaused);
            observations.put("pendingEventsWhilePaused", pausedStatus.pendingEvents());
            observations.put("projectionPaused", pausedStatus.paused());
            observations.put("caughtUpAfterResume", caughtUp);
            observations.put("finalStatus", fresh.status());

            String verdict = !visibleWhilePaused && caughtUp
                    ? "The command was accepted and the event stored while the projection was paused. The read model was stale, then caught up after resume."
                    : "The timing window was missed; run the scenario again to see the stale read.";
            return new DemoScenarioResult(
                    DemoScenario.STALE_READ.id(),
                    DemoScenario.STALE_READ.label(),
                    verdict,
                    observations);
        } catch (RuntimeException failure) {
            projection.resume();
            throw failure;
        }
    }

    private DemoScenarioResult optimisticConflict() {
        String orderId = placeSample("C-2004", "Donald Knuth",
                line("BK-01", "The Art of Computer Programming", 1, "199.00"));
        projection.awaitIdle(PROJECTION_WAIT);

        Order firstWriter = repository.load(orderId);
        Order staleWriter = repository.load(orderId);

        firstWriter.confirm();
        repository.save(firstWriter);

        String conflict = null;
        try {
            staleWriter.confirm();
            repository.save(staleWriter);
        } catch (OptimisticConcurrencyException failure) {
            conflict = failure.getMessage();
        }

        projection.awaitIdle(PROJECTION_WAIT);
        Order current = repository.load(orderId);
        OrderView view = queries.order(orderId);

        Map<String, Object> observations = new LinkedHashMap<>();
        observations.put("orderId", orderId);
        observations.put("firstWriterVersion", firstWriter.version());
        observations.put("staleWriterExpectedVersion", 1);
        observations.put("conflict", conflict);
        observations.put("finalWriteVersion", current.version());
        observations.put("readModelStatus", view.status());

        String verdict = conflict != null
                ? "The event store rejected the stale writer with an optimistic concurrency conflict. Only the first confirmation was stored."
                : "The stale write was not rejected; check the concurrency check in the event store.";
        return new DemoScenarioResult(
                DemoScenario.OPTIMISTIC_CONFLICT.id(),
                DemoScenario.OPTIMISTIC_CONFLICT.label(),
                verdict,
                observations);
    }

    private DemoScenarioResult rebuildReadModel() {
        if (eventStore.readAll().isEmpty()) {
            seedSampleData();
        }
        projection.awaitIdle(PROJECTION_WAIT);

        OrderStats before = queries.stats();
        ReadModelStatus statusBefore = projection.status();
        projection.rebuild();
        OrderStats after = queries.stats();
        ReadModelStatus statusAfter = projection.status();

        boolean same = before.totalOrders() == after.totalOrders()
                && before.grossRevenue().compareTo(after.grossRevenue()) == 0
                && before.customerCount() == after.customerCount();

        Map<String, Object> observations = new LinkedHashMap<>();
        observations.put("eventsReplayed", statusBefore.writeEvents());
        observations.put("ordersBefore", before.totalOrders());
        observations.put("ordersAfter", after.totalOrders());
        observations.put("customersBefore", before.customerCount());
        observations.put("customersAfter", after.customerCount());
        observations.put("grossRevenueBefore", before.grossRevenue());
        observations.put("grossRevenueAfter", after.grossRevenue());
        observations.put("caughtUpAfterRebuild", statusAfter.caughtUp());

        String verdict = same
                ? "The read model was cleared and rebuilt from the event store. The materialized view is identical, proving the event log is the source of truth."
                : "The rebuilt view differed from the original; inspect the projection for non-determinism.";
        return new DemoScenarioResult(
                DemoScenario.REBUILD_READ_MODEL.id(),
                DemoScenario.REBUILD_READ_MODEL.label(),
                verdict,
                observations);
    }

    public void pauseProjection() {
        projection.pause();
    }

    public void resumeProjection() {
        projection.resume();
    }

    public void rebuildProjection() {
        projection.rebuild();
    }

    public ReadModelStatus projectionStatus() {
        return projection.status();
    }

    public void reset() {
        projection.resume();
        projection.reset();
        eventStore.clear();
        commandLog.clear();
        log.info("Event store, read model, and command log reset");
    }

    private String placeSample(String customerId, String customerName, OrderLine... lines) {
        String orderId = UUID.randomUUID().toString();
        gateway.dispatch(new PlaceOrder(orderId, customerId, customerName, List.of(lines)));
        return orderId;
    }

    private static OrderLine line(String sku, String description, int quantity, String price) {
        return new OrderLine(sku, description, quantity, new BigDecimal(price));
    }

    private static String shortId(String id) {
        return id.substring(0, Math.min(8, id.length())).toUpperCase();
    }
}
