package com.krikbuzz.chat;

import com.krikbuzz.cluster.Cluster;
import com.krikbuzz.feed.LiveFeedService;
import com.krikbuzz.profile.ProfileRepository;
import com.krikbuzz.ws.BallSocketHandler;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Fan chat: POST a message, everyone watching the match receives it over the WebSocket. */
@RestController
public class ChatController {
    public record ChatRequest(String matchId, String text) {
    }

    private final LiveFeedService feed;
    private final ChatStore store;
    private final ModerationService moderation;
    private final BallSocketHandler socket;
    private final ProfileRepository profiles;
    private final Cluster cluster;
    private final RateLimiter limiter = new RateLimiter(5, 10_000);

    public ChatController(LiveFeedService feed, ChatStore store, ModerationService moderation, BallSocketHandler socket,
                          ProfileRepository profiles, Cluster cluster) {
        this.cluster = cluster;
        this.profiles = profiles;
        this.feed = feed;
        this.store = store;
        this.moderation = moderation;
        this.socket = socket;
    }

    /** The route from the problem statement: the match comes from the path, the body is just {"text": ...}. */
    @PostMapping("/api/matches/{id}/chat")
    public ResponseEntity<?> sendToMatch(@PathVariable String id, @RequestBody ChatRequest r,
                                         @AuthenticationPrincipal Jwt jwt) {
        return send(new ChatRequest(id, r.text()), jwt);
    }

    /** matchId defaults to "demo", like the WebSocket. Blocked messages count towards the limit too. */
    @PostMapping({"/chat", "/api/chat"})
    public ResponseEntity<?> send(@RequestBody ChatRequest r, @AuthenticationPrincipal Jwt jwt) {
        String matchId = r.matchId() == null || r.matchId().isBlank() ? "demo" : r.matchId();
        String text = r.text() == null ? "" : r.text().replaceAll("[\\p{Cntrl}\\s]+", " ").trim();
        if (text.isEmpty() || text.length() > 200) return error(400, "Write a message of up to 200 characters.", "INVALID");
        if (!matchId.equals("demo") && feed.match(matchId).isEmpty()) return error(404, "This match is not live right now.", "NOT_LIVE");

        long wait = waitSeconds(jwt.getSubject());
        if (wait > 0) {
            return ResponseEntity.status(429).header("Retry-After", String.valueOf(wait))
                    .body(Map.of("error", "Too fast. Wait " + wait + " seconds.", "code", "RATE_LIMITED"));
        }
        if (moderation.abusive(text)) return error(422, "Message blocked as abusive. Edit it and send again.", "ABUSIVE");

        ProfileRepository.Profile profile = profile(jwt.getSubject());
        String name = profile != null ? profile.username() : jwt.getClaimAsString("name");
        ChatMessage message = new ChatMessage("chat", UUID.randomUUID().toString(), matchId,
                name == null || name.isBlank() ? "Fan" : name, text, System.currentTimeMillis(),
                profile == null ? null : profile.uid(), profile == null ? null : profile.avatar());
        store.add(message);
        socket.publish(matchId, message);
        return ResponseEntity.status(201).body(message);
    }

    /** 5 messages per 10 seconds, counted across all instances when Redis is in use. */
    private long waitSeconds(String user) {
        if (cluster.enabled()) {
            try {
                return (cluster.limit("chat:" + user, 5, 10_000) + 999) / 1000;
            } catch (Exception e) {
                // Redis is unreachable: count on this instance only.
            }
        }
        return limiter.tryAcquire(user, System.currentTimeMillis());
    }

    private ProfileRepository.Profile profile(String subject) {
        try {
            return profiles.find(UUID.fromString(subject)).orElse(null);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ResponseEntity<?> error(int status, String message, String code) {
        return ResponseEntity.status(status).body(Map.of("error", message, "code", code));
    }
}
