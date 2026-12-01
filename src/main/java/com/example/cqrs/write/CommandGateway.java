package com.example.cqrs.write;

import com.example.cqrs.core.Command;
import com.example.cqrs.core.CommandBus;
import com.example.cqrs.domain.order.OrderCommand;
import com.example.cqrs.model.CommandResult;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Thin application boundary around the command bus. It records every command
 * so the dashboard can show the write side independently of the read side.
 */
@Component
public class CommandGateway {

    private final CommandBus commandBus;
    private final CommandLog commandLog;

    public CommandGateway(CommandBus commandBus, CommandLog commandLog) {
        this.commandBus = commandBus;
        this.commandLog = commandLog;
    }

    public CommandResult dispatch(Command command) {
        UUID commandId = UUID.randomUUID();
        String type = command.getClass().getSimpleName();
        String aggregateId = command instanceof OrderCommand orderCommand ? orderCommand.orderId() : null;
        Instant occurredAt = Instant.now();
        long started = System.nanoTime();

        try {
            commandBus.dispatch(command);
            long durationMs = (System.nanoTime() - started) / 1_000_000;
            CommandResult result = new CommandResult(
                    commandId, type, aggregateId, true, durationMs, occurredAt,
                    "Accepted by the write model");
            commandLog.record(result);
            return result;
        } catch (RuntimeException failure) {
            long durationMs = (System.nanoTime() - started) / 1_000_000;
            CommandResult result = new CommandResult(
                    commandId, type, aggregateId, false, durationMs, occurredAt,
                    failure.getMessage());
            commandLog.record(result);
            throw failure;
        }
    }
}
