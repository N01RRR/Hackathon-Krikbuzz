package com.krikbuzz.ask;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** "Ask the match", for live and completed matches. Needs a login, and each fan is rate limited. */
@RestController
public class AskController {
    public record AskRequest(String question) {
    }

    private final AskService service;
    private final int perMinute;
    private final Map<String, Deque<Long>> recent = new ConcurrentHashMap<>();

    public AskController(AskService service, AiProperties props) {
        this.service = service;
        this.perMinute = props.questionsPerMinute();
    }

    @PostMapping("/api/matches/{id}/ask")
    public ResponseEntity<?> ask(@PathVariable String id, @RequestBody AskRequest r, @AuthenticationPrincipal Jwt jwt) {
        String q = r.question() == null ? "" : r.question().replaceAll("\\s+", " ").trim();
        if (q.isEmpty() || q.length() > 200) return error(400, "Ask a question of up to 200 characters.");
        if (!allow(jwt.getSubject())) return error(429, "Too many questions. Wait a minute and try again.");
        return service.ask(id, q).<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> error(404, "There is no data for this match."));
    }

    private boolean allow(String user) {
        long now = System.currentTimeMillis();
        Deque<Long> times = recent.computeIfAbsent(user, k -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && now - times.peekFirst() > 60_000) times.pollFirst();
            if (times.size() >= perMinute) return false;
            times.addLast(now);
            return true;
        }
    }

    private static ResponseEntity<?> error(int status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}
