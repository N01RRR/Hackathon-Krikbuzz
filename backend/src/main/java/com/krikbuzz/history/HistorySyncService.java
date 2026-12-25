package com.krikbuzz.history;

import com.fasterxml.jackson.databind.JsonNode;
import com.krikbuzz.cluster.Cluster;
import com.krikbuzz.feed.SportmonksClient;
import com.krikbuzz.feed.SportmonksMapper;
import com.krikbuzz.match.Ball;
import com.krikbuzz.match.MatchSummary;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Keeps the archive up to date. Every few minutes it asks Sportmonks for recently finished matches and saves
 * the ones we do not have yet, with every delivery. When a live match ends, LiveFeedService asks for a sync
 * soon, so the match reaches the archive within a couple of minutes. A few matches are saved per round, so a
 * first run on a busy fortnight cannot use up the API allowance.
 */
@Service
public class HistorySyncService {
    private static final Logger log = LoggerFactory.getLogger(HistorySyncService.class);

    private static final int MAX_MATCHES = 50, REMOVE = 10;

    private final SportmonksClient client;
    private final HistoryRepository repo;
    private final Cluster cluster;
    private final int days;
    private final int batch;
    private volatile Instant syncAfter;
    private volatile Instant lastSync;
    private volatile String lastError;
    private volatile int lastSaved;

    public HistorySyncService(SportmonksClient client, HistoryRepository repo,
                              @Value("${sportmonks.history-days:30}") int days,
                              @Value("${sportmonks.history-batch:10}") int batch, Cluster cluster) {
        this.cluster = cluster;
        this.client = client;
        this.repo = repo;
        this.days = days;
        this.batch = batch;
    }

    /** Called when a live match disappears from the live list. The sync runs about 90 seconds later. */
    public void requestSync() {
        syncAfter = Instant.now().plusSeconds(90);
    }

    @Scheduled(initialDelay = 30000, fixedDelay = 30000)
    void syncIfRequested() {
        Instant at = syncAfter;
        if (cluster.leader() && at != null && !Instant.now().isBefore(at)) {
            syncAfter = null;
            sync();
        }
    }

    private Instant lastOnDemand = Instant.EPOCH;

    /**
     * "Load more" reached the end of the saved list: save the next batch now. At most once a minute for
     * everyone together, so visitors cannot use up the API allowance. Returns -1 when asked too soon.
     */
    public synchronized int loadMore() {
        if (Instant.now().isBefore(lastOnDemand.plusSeconds(60))) return -1;
        lastOnDemand = Instant.now();
        lastSaved = 0;
        sync();
        return lastSaved;
    }

    @Scheduled(initialDelay = 20000, fixedDelayString = "${sportmonks.history-sync-ms:300000}")
    void scheduledSync() {
        if (cluster.leader()) sync();
    }

    public synchronized void sync() {
        if (!client.configured()) return;
        int saved = 0;
        try {
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            for (int page = 1; page <= 5 && saved < batch; page++) {
                Map<String, String> filters = new LinkedHashMap<>();
                filters.put("filter[starts_between]", today.minusDays(days) + "," + today);
                filters.put("filter[status]", "Finished");
                filters.put("sort", "-starting_at");
                filters.put("page", String.valueOf(page));
                List<JsonNode> items = SportmonksMapper.items(client.get("/fixtures", "localteam,visitorteam,runs", filters));
                if (items.isEmpty()) break;
                for (JsonNode item : items) {
                    if (saved >= batch) break;
                    MatchSummary m = SportmonksMapper.match(item);
                    if (!"Finished".equalsIgnoreCase(m.status()) || repo.exists(m.id()) || repo.tooOld(m)) continue;
                    // One unreadable match must not stop every other match from being saved.
                    try {
                        saveOne(m);
                        saved++;
                    } catch (Exception e) {
                        log.warn("Skipped match {}: {}", m.id(), client.scrub(e.getMessage()));
                    }
                }
            }
            lastError = null;
            lastSync = Instant.now();
            lastSaved = saved;
            if (saved > 0) log.info("Saved {} completed matches to the archive.", saved);
        } catch (Exception e) {
            lastError = "Could not save completed matches: " + client.scrub(e.getMessage());
            log.warn(lastError);
        }
    }

    private void saveOne(MatchSummary listed) {
        JsonNode root = client.get("/fixtures/" + listed.id(), "balls.batsman,balls.bowler");
        List<Ball> balls = new ArrayList<>();
        for (SportmonksMapper.ParsedBall p : SportmonksMapper.balls(listed.id(), root.path("data"))) {
            balls.add(p.ball().withSeq(balls.size() + 1L)); // numbered 1, 2, 3 ... within this match
        }
        MatchSummary done = new MatchSummary(listed.id(), false, listed.status(), listed.note(), listed.type(),
                listed.maxOvers(), listed.startsAt(), listed.home(), listed.away(), listed.scores());
        try {
            repo.save(done, balls);
            int removed = repo.prune(MAX_MATCHES, REMOVE);
            if (removed > 0) log.info("Archive reached {} matches: removed the oldest {}.", MAX_MATCHES, removed);
        } catch (DuplicateKeyException ignored) {
            // Another sync saved it first. Nothing to do.
        }
    }

    public Map<String, Object> status() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("configured", client.configured());
        s.put("lastSync", lastSync);
        s.put("lastSavedInRound", lastSaved);
        s.put("lastError", lastError);
        s.put("windowDays", days);
        return s;
    }
}
