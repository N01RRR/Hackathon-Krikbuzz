package com.krikbuzz.history;

import com.krikbuzz.match.MatchSummary;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Completed matches. Public: anyone can browse them. */
@RestController
public class HistoryMatchController {
    private final HistoryRepository repo;
    private final HistorySyncService sync;

    public HistoryMatchController(HistoryRepository repo, HistorySyncService sync) {
        this.repo = repo;
        this.sync = sync;
    }

    @GetMapping("/api/history/matches")
    public Map<String, Object> list(@RequestParam(defaultValue = "") String query,
                                    @RequestParam(defaultValue = "10") int limit,
                                    @RequestParam(defaultValue = "0") int offset) {
        int size = Math.max(1, Math.min(limit, 50));
        int from = Math.max(0, offset);
        List<MatchSummary> items = repo.list(query, size, from);
        long total = repo.count(query);
        return Map.of("matches", items, "total", total, "hasMore", from + items.size() < total);
    }

    /** Fetches more finished matches from the provider. saved is -1 if someone asked less than a minute ago. */
    @PostMapping("/api/history/load-more")
    public Map<String, Object> loadMore() {
        int saved = sync.loadMore();
        return Map.of("saved", saved, "error", sync.status().get("lastError") == null ? "" : sync.status().get("lastError"));
    }

    @GetMapping("/api/history/matches/{id}")
    public ResponseEntity<?> one(@PathVariable String id) {
        return repo.find(id).<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElse(ResponseEntity.status(404).body(Map.of("error", "This match is not in the archive.")));
    }

    @GetMapping("/api/history/matches/{id}/balls")
    public ResponseEntity<?> balls(@PathVariable String id) {
        if (repo.find(id).isEmpty()) return ResponseEntity.status(404).body(Map.of("error", "This match is not in the archive."));
        return ResponseEntity.ok(Map.of("balls", repo.balls(id)));
    }

    /** Admin only (everything under /api/feed is). Shows when the archive last synced and any error. */
    @GetMapping("/api/feed/history")
    public Map<String, Object> status() {
        return sync.status();
    }
}
