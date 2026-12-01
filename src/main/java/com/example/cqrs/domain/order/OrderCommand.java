package com.example.cqrs.domain.order;

import com.example.cqrs.core.Command;

/** Commands that address one order stream. */
public interface OrderCommand extends Command {
    String orderId();
}
