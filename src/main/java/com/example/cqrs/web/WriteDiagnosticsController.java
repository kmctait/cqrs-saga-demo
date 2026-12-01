package com.example.cqrs.web;

import com.example.cqrs.core.EventStore;
import com.example.cqrs.model.CommandResult;
import com.example.cqrs.model.EventView;
import com.example.cqrs.write.CommandLog;
import com.example.cqrs.write.OrderNotFoundException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Diagnostic access to the write model. These endpoints are deliberately kept
 * under /api/write so the normal query API stays read-model-only.
 */
@RestController
@RequestMapping("/api/write")
public class WriteDiagnosticsController {

    private final EventStore eventStore;
    private final CommandLog commandLog;

    public WriteDiagnosticsController(EventStore eventStore, CommandLog commandLog) {
        this.eventStore = eventStore;
        this.commandLog = commandLog;
    }

    @GetMapping("/events")
    public List<EventView> events(@RequestParam(defaultValue = "50") int limit) {
        List<EventStore.StoredEvent> all = eventStore.readAll();
        return all.stream()
                .sorted((left, right) -> Long.compare(right.globalPosition(), left.globalPosition()))
                .limit(Math.max(1, Math.min(limit, 500)))
                .map(EventView::from)
                .toList();
    }

    @GetMapping("/orders/{orderId}/events")
    public List<EventView> orderEvents(@PathVariable String orderId) {
        List<EventStore.StoredEvent> stream = eventStore.readStream(orderId);
        if (stream.isEmpty()) {
            throw new OrderNotFoundException(orderId);
        }
        return stream.stream().map(EventView::from).toList();
    }

    @GetMapping("/commands")
    public List<CommandResult> commands(@RequestParam(defaultValue = "50") int limit) {
        return commandLog.recent(Math.max(1, Math.min(limit, 200)));
    }
}
