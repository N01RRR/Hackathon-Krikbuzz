package com.krikbuzz.match;

import com.fasterxml.jackson.databind.JsonNode;
import com.krikbuzz.feed.LiveFeedService;
import com.krikbuzz.feed.SportmonksMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class MatchController {
    private final BallStore store;
    private final LiveFeedService feed;

    public MatchController(BallStore store, LiveFeedService feed) {
        this.store = store;
        this.feed = feed;
    }

    /** The demo, which is always live, followed by the real matches live right now. */
    @GetMapping("/matches")
    public ResponseEntity<?> list() {
        List<MatchSummary> all = new ArrayList<>();
        feed.match("demo").ifPresent(all::add);
        // With the provider down or not set up, the demo is still listed.
        if (feed.unavailableReason() == null) all.addAll(feed.matches());
        return ResponseEntity.ok(all);
    }

    @GetMapping("/matches/{id}")
    public ResponseEntity<?> one(@PathVariable String id) {
        return feed.match(id).<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElse(ResponseEntity.status(404).body(Map.of("error", "This match is not live right now.")));
    }

    /** Catch-up endpoint: every ball after {@code since}, in order. */
    @GetMapping("/matches/{id}/balls")
    public Map<String, List<Ball>> balls(@PathVariable String id, @RequestParam(defaultValue = "0") long since) {
        return Map.of("balls", store.since(id, since));
    }

    @GetMapping("/feed/status")
    public Map<String, Object> status() {
        return feed.status();
    }

    /** Debug helper: the first three raw ball objects from the provider (never contains the token). */
    @GetMapping("/feed/sample")
    public Object sample() {
        var raw = feed.sampleRawBalls();
        if (raw == null) return Map.of("note", "No ball data fetched yet.");
        return SportmonksMapper.items(raw).stream().limit(3).toList();
    }

    /** Debug helper: totals for one innings straight from the raw provider balls, with and without extras fields. */
    @GetMapping("/feed/extras")
    public Object extras(@RequestParam(defaultValue = "S1") String scoreboard) {
        var raw = feed.sampleRawBalls();
        if (raw == null) return Map.of("note", "No ball data fetched yet.");
        int count = 0, runs = 0, withExtras = 0;
        List<String> extraBalls = new ArrayList<>();
        for (JsonNode b : SportmonksMapper.items(raw)) {
            if (!scoreboard.equals(b.path("scoreboard").asText())) continue;
            JsonNode s = b.path("score");
            int r = s.path("runs").asInt(0), nb = s.path("noball").asInt(0), nbr = s.path("noball_runs").asInt(0);
            int by = s.path("bye").asInt(0), lb = s.path("leg_bye").asInt(0);
            count++;
            runs += r;
            withExtras += r + nb + nbr + by + lb;
            String name = s.path("name").asText("");
            if (nb != 0 || nbr != 0 || by != 0 || lb != 0 || name.toLowerCase().matches(".*(wide|no ball|bye).*")) {
                extraBalls.add(b.path("ball").asText() + " | " + name + " | runs=" + r + " noball=" + nb
                        + " noball_runs=" + nbr + " bye=" + by + " leg_bye=" + lb);
            }
        }
        return Map.of("scoreboard", scoreboard, "ballsReceived", count, "sumOfRuns", runs,
                "sumWithExtraFields", withExtras, "extraBalls", extraBalls);
    }
}