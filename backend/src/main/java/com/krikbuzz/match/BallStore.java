package com.krikbuzz.match;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

/** In-memory ball log. Task 3 moves this into PostgreSQL. Each match has its own numbering: 1, 2, 3 ... */
@Component
public class BallStore {
    private final List<Ball> balls = new ArrayList<>();
    private final Set<String> keys = new HashSet<>();
    private final List<Consumer<Ball>> listeners = new CopyOnWriteArrayList<>();
    private final Map<String, Long> lastSeq = new HashMap<>();

    private final Map<String, Long> cycles = new HashMap<>();

    /** Starts a match again from ball 1. Only the looping demo match does this. */
    public synchronized void reset(String matchId, long cycle) {
        balls.removeIf(b -> b.matchId().equals(matchId));
        keys.removeIf(k -> k.startsWith(matchId + "|"));
        lastSeq.remove(matchId);
        cycles.put(matchId, cycle);
    }

    /** Which replay the match is on, 0 for real matches. */
    public synchronized long cycle(String matchId) {
        return cycles.getOrDefault(matchId, 0L);
    }

    /** Stores the ball only if the provider key has not been seen. Returns the stored ball with its seq. */
    public Optional<Ball> addIfNew(String key, Ball ball) {
        Ball stored;
        synchronized (this) {
            if (!keys.add(key)) return Optional.empty();
            stored = ball.withSeq(lastSeq.merge(ball.matchId(), 1L, Long::sum));
            balls.add(stored);
        }
        // Outside the lock: the socket handler has its own lock and reads this store while holding it.
        listeners.forEach(l -> l.accept(stored));
        return Optional.of(stored);
    }

    /** Every ball of the match after {@code since}, in order. */
    public synchronized List<Ball> since(String matchId, long since) {
        return balls.stream().filter(b -> b.matchId().equals(matchId) && b.seq() > since).toList();
    }

    public synchronized int count(String matchId) {
        return (int) balls.stream().filter(b -> b.matchId().equals(matchId)).count();
    }

    public synchronized Optional<Ball> last(String matchId) {
        for (int i = balls.size() - 1; i >= 0; i--) if (balls.get(i).matchId().equals(matchId)) return Optional.of(balls.get(i));
        return Optional.empty();
    }

    /** True once any delivery of that over has been bowled, which is when predictions for it lock. */
    public synchronized boolean hasBall(String matchId, int innings, int over) {
        return balls.stream().anyMatch(b -> b.matchId().equals(matchId) && b.innings() == innings && b.over() == over);
    }

    public synchronized List<Ball> over(String matchId, int innings, int over) {
        return balls.stream().filter(b -> b.matchId().equals(matchId) && b.innings() == innings && b.over() == over).toList();
    }

    public void onBall(Consumer<Ball> listener) {
        listeners.add(listener);
    }
}
