package com.example.cqrs.demo;

import com.example.cqrs.model.OrderView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api/demo")
public class DemoController {

    private final DemoService demo;

    public DemoController(DemoService demo) {
        this.demo = demo;
    }

    @GetMapping("/scenarios")
    public List<DemoScenarioInfo> scenarios() {
        return Arrays.stream(DemoScenario.values())
                .map(DemoScenarioInfo::from)
                .toList();
    }

    @PostMapping("/scenarios/{id}")
    public DemoScenarioResult run(@PathVariable String id) {
        return demo.run(DemoScenario.fromId(id));
    }

    @PostMapping("/seed")
    public List<OrderView> seed() {
        return demo.seedSampleData();
    }
}
