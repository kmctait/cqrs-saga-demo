package com.example.cqrs.demo;

import com.example.cqrs.model.ReadModelStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Operational controls for the read-model projection. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final DemoService demo;

    public AdminController(DemoService demo) {
        this.demo = demo;
    }

    @PostMapping("/read-model/pause")
    public ReadModelStatus pause() {
        demo.pauseProjection();
        return demo.projectionStatus();
    }

    @PostMapping("/read-model/resume")
    public ReadModelStatus resume() {
        demo.resumeProjection();
        return demo.projectionStatus();
    }

    @PostMapping("/read-model/rebuild")
    public ReadModelStatus rebuild() {
        demo.rebuildProjection();
        return demo.projectionStatus();
    }

    @PostMapping("/reset")
    public Map<String, Object> reset() {
        demo.reset();
        return Map.of("reset", true);
    }
}
