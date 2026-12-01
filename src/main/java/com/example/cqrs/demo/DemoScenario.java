package com.example.cqrs.demo;

/** One-click demonstrations of the CQRS behaviours shown in the dashboard. */
public enum DemoScenario {

    FULL_LIFECYCLE(
            "full-lifecycle",
            "Full order lifecycle",
            "Place, confirm, ship, and complete an order through the command bus, then read the final state from the read model only."),

    CANCELLATION(
            "cancellation",
            "Cancel before shipping",
            "Confirm an order and then cancel it. The write model rejects cancellation once an order has shipped."),

    STALE_READ(
            "stale-read",
            "Observe eventual consistency",
            "Pause the projection, place an order, and query the read model before and after resuming the projection."),

    OPTIMISTIC_CONFLICT(
            "optimistic-conflict",
            "Two writers race",
            "Load the same aggregate twice, save both, and let the event store reject the stale writer with a version conflict."),

    REBUILD_READ_MODEL(
            "rebuild-read-model",
            "Rebuild a materialized view",
            "Clear the read model and replay every stored event to regenerate it from the write-side source of truth.");

    private final String id;
    private final String label;
    private final String description;

    DemoScenario(String id, String label, String description) {
        this.id = id;
        this.label = label;
        this.description = description;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    public static DemoScenario fromId(String id) {
        for (DemoScenario scenario : values()) {
            if (scenario.id.equalsIgnoreCase(id) || scenario.name().equalsIgnoreCase(id)) {
                return scenario;
            }
        }
        throw new IllegalArgumentException("Unknown demo scenario: " + id);
    }
}
