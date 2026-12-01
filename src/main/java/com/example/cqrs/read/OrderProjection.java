package com.example.cqrs.read;

import com.example.cqrs.config.CqrsProperties;
import com.example.cqrs.core.DomainEvent;
import com.example.cqrs.core.EventBus;
import com.example.cqrs.core.EventStore;
import com.example.cqrs.core.InMemoryEventStore;
import com.example.cqrs.model.ReadModelStatus;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingDeque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Asynchronous event handler that projects write-model events into the read
 * model. Delivery is at-least-once in spirit: applied event ids are tracked so
 * duplicate delivery cannot corrupt the views. The configurable delay makes
 * eventual consistency easy to observe in the dashboard.
 */
@Component
public class OrderProjection {

    private static final Logger log = LoggerFactory.getLogger(OrderProjection.class);

    private final EventBus eventBus;
    private final InMemoryEventStore eventStore;
    private final OrderReadModel readModel;
    private final long delayMs;

    private final BlockingDeque<DomainEvent> queue = new LinkedBlockingDeque<>();
    private final Set<UUID> appliedEventIds = ConcurrentHashMap.newKeySet();
    private final AtomicInteger inFlight = new AtomicInteger();
    private final AtomicBoolean paused = new AtomicBoolean(false);
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final ReentrantLock applyLock = new ReentrantLock();
    private final Object pauseMonitor = new Object();

    private volatile Instant lastAppliedAt;
    private volatile String lastEventType;
    private Thread worker;

    public OrderProjection(
            EventBus eventBus,
            InMemoryEventStore eventStore,
            OrderReadModel readModel,
            CqrsProperties properties) {
        this.eventBus = eventBus;
        this.eventStore = eventStore;
        this.readModel = readModel;
        this.delayMs = Math.max(0, properties.getProjectionDelayMs());
    }

    @PostConstruct
    void start() {
        eventBus.subscribe(queue::add);
        worker = new Thread(this::runLoop, "order-read-model-projection");
        worker.setDaemon(true);
        worker.start();
        log.info("Read-model projection started with {} ms per-event delay", delayMs);
    }

    @PreDestroy
    void stop() {
        running.set(false);
        if (worker != null) {
            worker.interrupt();
        }
    }

    private void runLoop() {
        while (running.get()) {
            DomainEvent event;
            try {
                awaitResumed();
                event = queue.poll(200, TimeUnit.MILLISECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
            if (event == null) {
                continue;
            }
            if (paused.get()) {
                queue.offerFirst(event);
                continue;
            }

            inFlight.incrementAndGet();
            try {
                if (delayMs > 0) {
                    try {
                        Thread.sleep(delayMs);
                    } catch (InterruptedException interrupted) {
                        queue.offerFirst(event);
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                if (paused.get()) {
                    // Put the event back at the head and wait until the
                    // projection is resumed. This keeps pause/resume lossless
                    // and deterministic while still allowing maintenance
                    // (rebuild/reset) to reach in-flight == 0.
                    queue.offerFirst(event);
                    continue;
                }

                applyLock.lock();
                try {
                    if (appliedEventIds.add(event.eventId())) {
                        readModel.apply(event);
                        lastAppliedAt = Instant.now();
                        lastEventType = event.getClass().getSimpleName();
                    }
                } finally {
                    applyLock.unlock();
                }
            } finally {
                inFlight.decrementAndGet();
            }
        }
    }

    private void awaitResumed() throws InterruptedException {
        synchronized (pauseMonitor) {
            while (paused.get() && running.get()) {
                pauseMonitor.wait(200);
            }
        }
    }

    public void pause() {
        paused.set(true);
    }

    public void resume() {
        paused.set(false);
        synchronized (pauseMonitor) {
            pauseMonitor.notifyAll();
        }
    }

    public boolean isPaused() {
        return paused.get();
    }

    /** Waits until every event that has been published has been projected. */
    public boolean awaitIdle(Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (isCaughtUp()) {
                return true;
            }
            try {
                Thread.sleep(10);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return isCaughtUp();
    }

    private boolean isCaughtUp() {
        long writeEvents = eventStore.readAll().size();
        return !paused.get()
                && queue.isEmpty()
                && inFlight.get() == 0
                && appliedEventIds.size() >= writeEvents;
    }

    /**
     * Replays the event store from the beginning and replaces both read
     * models. This is the "regenerate a materialized view" capability that
     * event sourcing gives CQRS.
     */
    public void rebuild() {
        boolean wasPaused = paused.get();
        paused.set(true);
        awaitInFlight();

        List<EventStore.StoredEvent> events = eventStore.readAll();
        applyLock.lock();
        try {
            queue.clear();
            readModel.reset();
            appliedEventIds.clear();
            for (EventStore.StoredEvent stored : events) {
                if (appliedEventIds.add(stored.event().eventId())) {
                    readModel.apply(stored.event());
                }
            }
            lastAppliedAt = Instant.now();
            lastEventType = events.isEmpty()
                    ? null
                    : events.get(events.size() - 1).event().getClass().getSimpleName();
        } finally {
            applyLock.unlock();
        }

        paused.set(wasPaused);
        if (!wasPaused) {
            synchronized (pauseMonitor) {
                pauseMonitor.notifyAll();
            }
        }
        log.info("Rebuilt read model from {} stored event(s)", events.size());
    }

    /** Clears the projection. Used by the admin reset endpoint. */
    public void reset() {
        boolean wasPaused = paused.get();
        paused.set(true);
        awaitInFlight();
        applyLock.lock();
        try {
            queue.clear();
            appliedEventIds.clear();
            readModel.reset();
            lastAppliedAt = null;
            lastEventType = null;
        } finally {
            applyLock.unlock();
        }
        paused.set(wasPaused);
        if (!wasPaused) {
            synchronized (pauseMonitor) {
                pauseMonitor.notifyAll();
            }
        }
    }

    private void awaitInFlight() {
        while (inFlight.get() > 0) {
            try {
                Thread.sleep(5);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    public ReadModelStatus status() {
        long writeEvents = eventStore.readAll().size();
        long processed = appliedEventIds.size();
        int pending = (int) Math.max(queue.size() + inFlight.get(), Math.max(0, writeEvents - processed));
        return new ReadModelStatus(
                paused.get(),
                pending == 0 && !paused.get() && processed >= writeEvents,
                processed,
                writeEvents,
                pending,
                readModel.orderCount(),
                readModel.customerCount(),
                lastAppliedAt,
                lastEventType,
                delayMs);
    }

    public OrderReadModel readModel() {
        return readModel;
    }
}
