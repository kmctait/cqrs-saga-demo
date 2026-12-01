package com.example.cqrs.web;

import com.example.cqrs.domain.order.commands.CancelOrder;
import com.example.cqrs.domain.order.commands.CompleteOrder;
import com.example.cqrs.domain.order.commands.ConfirmOrder;
import com.example.cqrs.domain.order.commands.PlaceOrder;
import com.example.cqrs.domain.order.commands.ShipOrder;
import com.example.cqrs.model.CommandResult;
import com.example.cqrs.write.CommandGateway;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Command endpoints. They accept intent and return an acknowledgement; they are
 * not used to read data back. Clients must query the read model for that.
 */
@RestController
@RequestMapping("/api/commands")
public class CommandController {

    private final CommandGateway gateway;

    public CommandController(CommandGateway gateway) {
        this.gateway = gateway;
    }

    @PostMapping("/orders")
    public ResponseEntity<CommandResult> place(@RequestBody PlaceOrderRequest request) {
        PlaceOrder command = request.toCommand();
        CommandResult result = gateway.dispatch(command);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @PostMapping("/orders/{orderId}/confirm")
    public CommandResult confirm(@PathVariable String orderId) {
        return gateway.dispatch(new ConfirmOrder(orderId));
    }

    @PostMapping("/orders/{orderId}/ship")
    public CommandResult ship(
            @PathVariable String orderId,
            @RequestBody(required = false) ShipOrderRequest request) {
        String tracking = request == null || request.trackingNumber() == null
                || request.trackingNumber().isBlank()
                ? defaultTrackingNumber()
                : request.trackingNumber();
        return gateway.dispatch(new ShipOrder(orderId, tracking));
    }

    @PostMapping("/orders/{orderId}/complete")
    public CommandResult complete(@PathVariable String orderId) {
        return gateway.dispatch(new CompleteOrder(orderId));
    }

    @PostMapping("/orders/{orderId}/cancel")
    public CommandResult cancel(
            @PathVariable String orderId,
            @RequestBody(required = false) CancelOrderRequest request) {
        String reason = request == null || request.reason() == null || request.reason().isBlank()
                ? "Cancelled by customer"
                : request.reason();
        return gateway.dispatch(new CancelOrder(orderId, reason));
    }

    private static String defaultTrackingNumber() {
        return "TRK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
