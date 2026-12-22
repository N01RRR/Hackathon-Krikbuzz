package com.krikbuzz.match;

import java.util.HashSet;
import java.util.List;
import java.util.ArrayList;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

/** In-memory ball log. Task 3 moves this into PostgreSQL. Sequence numbers only ever grow. */
@Component
public class BallStore {
    private final List<Ball> balls = new ArrayList<>();
    private final Set<String> keys = new HashSet<>();
    private final List<Consumer<Ball>> listeners = new CopyOnWriteArrayList<>();
    private long seq = 0;

    /** Stores the ball only if the provider key has not been seen. Returns the stored ball with its seq. */
    public synchronized Optional<Ball> addIfNew(String key, Ball ball) {
        if (!keys.add(key)) return Optional.empty();
        Ball stored = ball.withSeq(++seq);
        balls.add(stored);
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

    public void onBall(Consumer<Ball> listener) {
        listeners.add(listener);
    }
}
