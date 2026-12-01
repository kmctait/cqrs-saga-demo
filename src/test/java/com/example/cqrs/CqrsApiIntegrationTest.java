package com.example.cqrs;

import com.example.cqrs.demo.DemoService;
import com.example.cqrs.read.OrderProjection;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "cqrs.projection-delay-ms=0",
        "cqrs.seed-on-startup=false"
})
@AutoConfigureMockMvc
class CqrsApiIntegrationTest {

    private static final Duration WAIT = Duration.ofSeconds(10);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private DemoService demo;

    @Autowired
    private OrderProjection projection;

    @BeforeEach
    void reset() {
        demo.reset();
    }

    @Test
    void commandIsAcceptedAndEventuallyVisibleInTheReadModel() throws Exception {
        String orderId = placeOrder("C-9001", "Ada Lovelace", "KB-01", 2, "89.50");

        assertTrue(projection.awaitIdle(WAIT), "projection should catch up");
        mockMvc.perform(get("/api/queries/orders/{id}", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(orderId))
                .andExpect(jsonPath("$.customerName").value("Ada Lovelace"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.itemCount").value(2))
                .andExpect(jsonPath("$.total").value(179.00));
    }

    @Test
    void fullLifecycleUsesCommandsAndReadsOnlyTheProjection() throws Exception {
        String orderId = placeOrder("C-9002", "Grace Hopper", "MN-27", 1, "329.00");

        mockMvc.perform(post("/api/commands/orders/{id}/confirm", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(true));
        mockMvc.perform(post("/api/commands/orders/{id}/ship", orderId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trackingNumber\":\"TRK-TEST-1\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/commands/orders/{id}/complete", orderId))
                .andExpect(status().isOk());

        assertTrue(projection.awaitIdle(WAIT));
        mockMvc.perform(get("/api/queries/orders/{id}", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.trackingNumber").value("TRK-TEST-1"));

        mockMvc.perform(get("/api/write/orders/{id}/events", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].type").value("OrderPlaced"))
                .andExpect(jsonPath("$[3].type").value("OrderCompleted"));
    }

    @Test
    void invalidTransitionIsRejectedAndRecordedInTheCommandLog() throws Exception {
        String orderId = placeOrder("C-9003", "Alan Turing", "DK-01", 1, "499.00");

        mockMvc.perform(post("/api/commands/orders/{id}/ship", orderId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("confirmed")));

        mockMvc.perform(get("/api/write/commands"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].commandType").value("ShipOrder"))
                .andExpect(jsonPath("$[0].accepted").value(false));
    }

    @Test
    void queryingAnUnprojectedOrderReturns404() throws Exception {
        mockMvc.perform(get("/api/queries/orders/{id}", "does-not-exist"))
                .andExpect(status().isNotFound());
    }

    @Test
    void pausedProjectionMakesTheReadModelStale() throws Exception {
        demo.pauseProjection();
        String orderId;
        try {
            orderId = placeOrder("C-9004", "Edsger Dijkstra", "SW-01", 1, "24.00");
            mockMvc.perform(get("/api/queries/orders/{id}", orderId))
                    .andExpect(status().isNotFound());
            mockMvc.perform(get("/api/queries/read-model"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.paused").value(true))
                    .andExpect(jsonPath("$.pendingEvents").value(1));
        } finally {
            demo.resumeProjection();
        }

        assertTrue(projection.awaitIdle(WAIT));
        mockMvc.perform(get("/api/queries/orders/{id}", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void rebuildingTheProjectionProducesTheSameView() throws Exception {
        placeOrder("C-9005", "Katherine Johnson", "NB-09", 3, "6.50");
        assertTrue(projection.awaitIdle(WAIT));

        String before = mockMvc.perform(get("/api/queries/stats"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        mockMvc.perform(post("/api/admin/read-model/rebuild"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.caughtUp").value(true))
                .andExpect(jsonPath("$.processedEvents").value(1));

        String after = mockMvc.perform(get("/api/queries/stats"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode beforeNode = mapper.readTree(before);
        JsonNode afterNode = mapper.readTree(after);
        assertTrue(beforeNode.get("totalOrders").asInt() == afterNode.get("totalOrders").asInt());
        assertTrue(beforeNode.get("grossRevenue").decimalValue()
                .compareTo(afterNode.get("grossRevenue").decimalValue()) == 0);
    }

    @Test
    void adminResetClearsBothSides() throws Exception {
        placeOrder("C-9006", "Margaret Hamilton", "HD-03", 1, "249.00");
        assertTrue(projection.awaitIdle(WAIT));

        mockMvc.perform(post("/api/admin/reset"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reset").value(true));

        mockMvc.perform(get("/api/queries/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/write/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/queries/read-model"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.writeEvents").value(0))
                .andExpect(jsonPath("$.processedEvents").value(0));
    }

    @Test
    void rebuildWhilePausedDoesNotLosePendingEventsOrHang() throws Exception {
        demo.pauseProjection();
        String orderId = placeOrder("C-9008", "Frances Allen", "CP-01", 1, "75.00");
        try {
            demo.rebuildProjection();
            mockMvc.perform(get("/api/queries/read-model"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.paused").value(true))
                    .andExpect(jsonPath("$.processedEvents").value(1))
                    .andExpect(jsonPath("$.projectedOrders").value(1));
        } finally {
            demo.resumeProjection();
        }

        assertTrue(projection.awaitIdle(WAIT));
        mockMvc.perform(get("/api/queries/orders/{id}", orderId))
                .andExpect(status().isOk());
    }

    @Test
    void staleReadScenarioShowsEventualConsistency() throws Exception {
        mockMvc.perform(post("/api/demo/scenarios/stale-read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scenario").value("stale-read"))
                .andExpect(jsonPath("$.observations.visibleWhilePaused").value(false))
                .andExpect(jsonPath("$.observations.caughtUpAfterResume").value(true));
        assertFalse(projection.isPaused());
    }

    @Test
    void customerReadModelAnswersADifferentQueryShape() throws Exception {
        placeOrder("C-9007", "Barbara Liskov", "TB-07", 1, "119.00");
        placeOrder("C-9007", "Barbara Liskov", "TB-08", 1, "139.00");
        assertTrue(projection.awaitIdle(WAIT));

        mockMvc.perform(get("/api/queries/customers/{id}/orders", "C-9007"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderCount").value(2))
                .andExpect(jsonPath("$.lifetimeValue").value(258.00))
                .andExpect(jsonPath("$.orders.length()").value(2));
    }

    private String placeOrder(String customerId, String customerName,
                              String sku, int quantity, String price) throws Exception {
        String body = """
                {
                  "customerId": "%s",
                  "customerName": "%s",
                  "lines": [
                    {"sku": "%s", "description": "Test item", "quantity": %d, "unitPrice": %s}
                  ]
                }
                """.formatted(customerId, customerName, sku, quantity, price);

        String response = mockMvc.perform(post("/api/commands/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accepted").value(true))
                .andReturn().getResponse().getContentAsString();

        return mapper.readTree(response).get("aggregateId").asText();
    }
}
