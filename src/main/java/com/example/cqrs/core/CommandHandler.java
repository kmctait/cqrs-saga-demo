package com.example.cqrs.core;

@FunctionalInterface
public interface CommandHandler<C extends Command> {
    void handle(C command);
}
