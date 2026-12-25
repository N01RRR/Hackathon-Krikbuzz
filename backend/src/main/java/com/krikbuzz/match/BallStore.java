package com.krikbuzz.match;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * The ball log: saved to the database first, then served from memory. Each match is numbered 1, 2, 3 ...
 * and the numbers never restart. The demo plays one match after another (a "cycle"); the current one and the
 * one before are kept, so a fan reconnecting across the change misses nothing.
 */
@Component
public class BallStore {
    private final BallRepository repo; // null only in plain unit tests
    private final Object writing = new Object(); // one write at a time, without blocking readers
    private final List<Ball> balls = new ArrayList<>();
    private final Map<String, Long> keys = new LinkedHashMap<>(); // "match key" -> seq
    private final List<Consumer<Ball>> listeners = new CopyOnWriteArrayList<>();
    private final Map<String, Long> lastSeq = new HashMap<>();
    private final Map<String, Long> cycles = new HashMap<>();
    private final Map<String, Long> firstSeqs = new HashMap<>(); // where the current cycle starts

    public BallStore() {
        this.repo = null;
    }

    @Autowired
    public BallStore(BallRepository repo) {
        this.repo = repo;
        load();
    }

    private void load() {
        for (BallRepository.Row row : repo.load()) {
            Ball b = row.ball();
            if (cycle(b.matchId()) != row.cycle()) {
                cycles.put(b.matchId(), row.cycle());
                firstSeqs.put(b.matchId(), b.seq());
            }
            balls.add(b);
            keys.put(b.matchId() + " " + row.key(), b.seq());
            lastSeq.put(b.matchId(), b.seq());
        }
    }

    /** Starts the demo's next match. Numbering carries on; anything older than the last match is removed. */
    public void startMatch(String matchId, long cycle) {
        synchronized (writing) {
            long keepFrom = firstSeq(matchId);
            synchronized (this) {
                balls.removeIf(b -> b.matchId().equals(matchId) && b.seq() < keepFrom);
                keys.entrySet().removeIf(e -> e.getKey().startsWith(matchId + " ") && e.getValue() < keepFrom);
                cycles.put(matchId, cycle);
                firstSeqs.put(matchId, lastSeq.getOrDefault(matchId, 0L) + 1);
            }
            if (repo != null) repo.deleteBefore(matchId, keepFrom);
        }
    }

    /** Which demo match this is, 0 for real matches. */
    public synchronized long cycle(String matchId) {
        return cycles.getOrDefault(matchId, 0L);
    }

    /** The seq of the current match's first ball. */
    public synchronized long firstSeq(String matchId) {
        return firstSeqs.getOrDefault(matchId, 1L);
    }

    /** Stores the ball only if the provider key has not been seen. Returns the stored ball with its seq. */
    public Optional<Ball> addIfNew(String key, Ball ball) {
        String fullKey = ball.matchId() + " " + key;
        Ball stored;
        synchronized (writing) {
            synchronized (this) {
                if (keys.containsKey(fullKey)) return Optional.empty();
                stored = ball.withSeq(lastSeq.getOrDefault(ball.matchId(), 0L) + 1);
            }
            // Saved before anyone sees it. If the database refuses, nothing changes and the caller can retry.
            if (repo != null) repo.save(key, cycle(ball.matchId()), stored);
            synchronized (this) {
                keys.put(fullKey, stored.seq());
                lastSeq.put(stored.matchId(), stored.seq());
                balls.add(stored);
            }
        }
        // Outside the lock: the socket handler has its own lock and reads this store while holding it.
        listeners.forEach(l -> l.accept(stored));
        return Optional.of(stored);
    }

    /**
     * Every ball after {@code since}, in order. A newcomer (since 0) gets the current match only; a fan who
     * is reconnecting also gets what they missed at the end of the previous one.
     */
    public synchronized List<Ball> since(String matchId, long since) {
        long after = since > 0 ? since : firstSeq(matchId) - 1;
        return balls.stream().filter(b -> b.matchId().equals(matchId) && b.seq() > after).toList();
    }

    public synchronized int count(String matchId) {
        return since(matchId, 0).size();
    }

    public synchronized Optional<Ball> last(String matchId) {
        List<Ball> current = since(matchId, 0);
        return current.isEmpty() ? Optional.empty() : Optional.of(current.get(current.size() - 1));
    }

    /** True once any delivery of that over has been bowled, which is when predictions for it lock. */
    public synchronized boolean hasBall(String matchId, int innings, int over) {
        return !over(matchId, innings, over).isEmpty();
    }

    public synchronized List<Ball> over(String matchId, int innings, int over) {
        return since(matchId, 0).stream().filter(b -> b.innings() == innings && b.over() == over).toList();
    }

    /** Swaps in the commentary for a stored ball, unless the demo has moved on to another match. */
    public boolean setLine(String matchId, long cycle, long seq, String line) {
        synchronized (writing) {
            Ball changed = null;
            synchronized (this) {
                if (cycle(matchId) != cycle) return false;
                for (int i = balls.size() - 1; i >= 0 && changed == null; i--) {
                    Ball b = balls.get(i);
                    if (b.seq() == seq && b.matchId().equals(matchId)) {
                        changed = b.withLine(line);
                        balls.set(i, changed);
                    }
                }
            }
            if (changed != null && repo != null) repo.update(changed);
            return changed != null;
        }
    }

    public synchronized long lastSeq(String matchId) {
        return lastSeq.getOrDefault(matchId, 0L);
    }

    /** Reads everything from the database again, after falling behind another instance. */
    public void reload() {
        if (repo == null) return;
        synchronized (writing) {
            synchronized (this) {
                balls.clear();
                keys.clear();
                lastSeq.clear();
                cycles.clear();
                firstSeqs.clear();
                load();
            }
        }
    }

    /** A ball the leader has already saved. No listeners: scoring and commentary happen on the leader. */
    public synchronized void applyRemote(Ball b) {
        if (b.seq() <= lastSeq(b.matchId())) return;
        balls.add(b);
        lastSeq.put(b.matchId(), b.seq());
    }

    /** The leader started the demo's next match. */
    public synchronized void applyNewMatch(String matchId, long cycle, long firstSeq) {
        long keepFrom = firstSeq(matchId);
        balls.removeIf(b -> b.matchId().equals(matchId) && b.seq() < keepFrom);
        cycles.put(matchId, cycle);
        firstSeqs.put(matchId, firstSeq);
    }

    /** Commentary the leader has already saved. */
    public synchronized void applyLine(String matchId, long cycle, long seq, String line) {
        if (cycle(matchId) != cycle) return;
        balls.replaceAll(b -> b.matchId().equals(matchId) && b.seq() == seq ? b.withLine(line) : b);
    }

    public void onBall(Consumer<Ball> listener) {
        listeners.add(listener);
    }
}
