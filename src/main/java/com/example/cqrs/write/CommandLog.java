package com.example.cqrs.write;

import com.example.cqrs.model.CommandResult;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** In-memory audit log of commands for the dashboard. */
@Component
public class CommandLog {

    private static final int MAX_ENTRIES = 200;

    private final Deque<CommandResult> entries = new ArrayDeque<>();

    public synchronized void record(CommandResult result) {
        entries.addFirst(result);
        while (entries.size() > MAX_ENTRIES) {
            entries.removeLast();
        }
    }

    public synchronized List<CommandResult> recent(int limit) {
        int count = Math.max(0, Math.min(limit, entries.size()));
        List<CommandResult> result = new ArrayList<>(count);
        int index = 0;
        for (CommandResult entry : entries) {
            if (index++ >= count) {
                break;
            }
            result.add(entry);
        }
        return result;
    }

    public synchronized void clear() {
        entries.clear();
    }
}
