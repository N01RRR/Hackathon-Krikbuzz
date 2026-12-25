package com.krikbuzz.feed;

import com.fasterxml.jackson.databind.JsonNode;
import com.krikbuzz.cluster.Cluster;
import com.krikbuzz.demo.DemoService;
import com.krikbuzz.history.HistorySyncService;
import com.krikbuzz.match.BallStore;
import com.krikbuzz.match.MatchSummary;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Polls Sportmonks and turns it into our own feed. One poll serves every fan, so API usage does not grow
 * with the number of connected users. New balls get a sequence number and are pushed to the WebSocket hub.
 */
@Service
public class LiveFeedService {
    private static final Logger log = LoggerFactory.getLogger(LiveFeedService.class);

    private final SportmonksClient client;
    private final BallStore store;
    private final HistorySyncService history;

    private volatile List<MatchSummary> matches; // null until the first successful poll
    private volatile String lastError;
    private volatile Instant lastMatchesPoll;
    private volatile Instant lastBallsPoll;
    private volatile JsonNode lastRawBalls;

    private final DemoService demo;
    private final Cluster cluster;

    public LiveFeedService(SportmonksClient client, BallStore store, HistorySyncService history, DemoService demo,
                           Cluster cluster) {
        this.cluster = cluster;
        this.demo = demo;
        this.client = client;
        this.store = store;
        this.history = history;
    }

    @Scheduled(initialDelay = 1000, fixedDelayString = "${sportmonks.poll-matches-ms:10000}")
    void pollMatches() {
        if (!client.configured()) return;
        try {
            JsonNode root = client.get("/livescores", "localteam,visitorteam,runs");
            List<MatchSummary> list = new ArrayList<>();
            for (JsonNode f : SportmonksMapper.items(root)) list.add(SportmonksMapper.match(f));
            java.util.Set<String> nowLive = list.stream().map(MatchSummary::id).collect(java.util.stream.Collectors.toSet());
            List<MatchSummary> before = matches;
            if (before != null && before.stream().anyMatch(old -> old.live() && !nowLive.contains(old.id()))) {
                history.requestSync(); // a live match just ended: save it to the archive soon
            }
            matches = list;
            lastError = null;
            lastMatchesPoll = Instant.now();
        } catch (Exception e) {
            fail("livescores", e);
        }
    }

    @Scheduled(initialDelay = 3000, fixedDelayString = "${sportmonks.poll-balls-ms:5000}")
    void pollBalls() {
        List<MatchSummary> current = matches;
        if (!cluster.leader() || !client.configured() || current == null) return;
        for (MatchSummary m : current) {
            if (!m.live()) continue;
            try {
                JsonNode root = client.get("/fixtures/" + m.id(), "balls.batsman,balls.bowler");
                JsonNode fixture = root.path("data");
                lastRawBalls = fixture.path("balls");
                for (var p : SportmonksMapper.balls(m.id(), fixture)) store.addIfNew(m.id() + "|" + p.key(), p.ball());
                lastBallsPoll = Instant.now();
            } catch (Exception e) {
                fail("fixture " + m.id(), e);
            }
        }
    }

    private void fail(String what, Exception e) {
        lastError = "Could not read " + what + ": " + client.scrub(e.getMessage());
        log.warn(lastError);
    }

    /** Null when everything is fine, otherwise a message the UI can show. */
    public String unavailableReason() {
        if (!client.configured()) return "The live feed is not set up. Add SPORTMONKS_TOKEN on the server.";
        if (matches == null) return lastError != null ? lastError : "The live feed is starting up. Try again in a few seconds.";
        return null;
    }

    public List<MatchSummary> matches() {
        return matches == null ? List.of() : matches;
    }

    /** A live match, or the demo match (which is not part of the live list). */
    public Optional<MatchSummary> match(String id) {
        if (DemoService.ID.equals(id)) return demo.match();
        return matches().stream().filter(m -> m.id().equals(id)).findFirst();
    }

    public Map<String, Object> status() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("configured", client.configured());
        s.put("liveMatches", matches().stream().filter(MatchSummary::live).count());
        s.put("apiCalls", client.calls());
        s.put("lastMatchesPoll", lastMatchesPoll);
        s.put("lastBallsPoll", lastBallsPoll);
        s.put("lastError", lastError);
        return s;
    }

    /** First few raw ball objects from the last poll, to check field names against the real API. */
    public JsonNode sampleRawBalls() {
        return lastRawBalls;
    }
}
