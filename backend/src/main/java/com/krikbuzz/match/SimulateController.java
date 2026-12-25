package com.krikbuzz.match;

import com.krikbuzz.demo.DemoService;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Admin only (see SecurityConfig): bowls the next ball of the demo match straight away. */
@RestController
public class SimulateController {
    private final DemoService demo;

    public SimulateController(DemoService demo) {
        this.demo = demo;
    }

    @PostMapping("/api/matches/{id}/simulate")
    public ResponseEntity<?> simulate(@PathVariable String id) {
        if (!DemoService.ID.equals(id))
            return ResponseEntity.status(400).body(Map.of("error", "Only the demo match can be simulated."));
        return demo.simulate().<ResponseEntity<?>>map(ball -> ResponseEntity.ok(Map.of("ball", ball)))
                .orElseGet(() -> ResponseEntity.status(409).body(Map.of("error", "Could not bowl a ball just now. Try again.")));
    }
}
