package com.example.cqrs.core;

import java.util.HashMap;
import java.util.Map;

/**
 * Minimal in-process command bus: one handler per command type.
 */
public final class CommandBus {

    private final Map<Class<?>, CommandHandler<?>> handlers = new HashMap<>();

    public <C extends Command> void register(Class<C> type, CommandHandler<C> handler) {
        handlers.put(type, handler);
    }

    public <C extends Command> void dispatch(C command) {
        @SuppressWarnings("unchecked")
        CommandHandler<C> handler = (CommandHandler<C>) handlers.get(command.getClass());
        if (handler == null) {
            throw new IllegalStateException("No handler registered for " + command.getClass().getSimpleName());
        }
        handler.handle(command);
    }
}
