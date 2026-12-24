package com.krikbuzz.prediction;

import com.krikbuzz.match.Ball;
import com.krikbuzz.match.BallStore;
import com.krikbuzz.ws.BallSocketHandler;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Scores predictions when an over finishes (its sixth legal ball) and pushes the new leaderboard to fans.
 * Scoring runs on its own thread, so it can never slow down the live ball feed.
 */
@Service
public class PredictionService {
    private static final Logger log = LoggerFactory.getLogger(PredictionService.class);
    public static final List<String> BUCKETS = List.of("0-5", "6-10", "11+");

    private final PredictionRepository repo;
    private final BallStore store;
    private final BallSocketHandler ws;
    private final ExecutorService scorer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "prediction-scorer");
        t.setDaemon(true);
        return t;
    });

    public PredictionService(PredictionRepository repo, BallStore store, BallSocketHandler ws) {
        this.repo = repo;
        this.store = store;
        this.ws = ws;
        store.onBall(this::onBall);
    }

    /** "0–5", "6 - 10" and "11+" are all accepted. Returns null for anything else. */
    public static String normalize(String raw) {
        if (raw == null) return null;
        String b = raw.trim().replace('–', '-').replace('—', '-').replace(" ", "");
        return BUCKETS.contains(b) ? b : null;
    }

    public static String bucketOf(int runs) {
        return runs <= 5 ? "0-5" : runs <= 10 ? "6-10" : "11+";
    }

    /** 10 for the right bucket, 3 for the bucket next to it, otherwise 0. */
    public static int points(String predicted, String actual) {
        int diff = Math.abs(BUCKETS.indexOf(predicted) - BUCKETS.indexOf(actual));
        return diff == 0 ? 10 : diff == 1 ? 3 : 0;
    }

    private void onBall(Ball b) {
        if (!b.legal()) return;
        scorer.submit(() -> {
            try {
                scoreOver(b.matchId(), b.innings(), b.over());
            } catch (Exception e) {
                log.warn("Could not score over {} of innings {} in match {}: {}", b.over(), b.innings(), b.matchId(), e.getMessage());
            }
        });
    }

    void scoreOver(String matchId, int innings, int over) {
        List<Ball> balls = store.over(matchId, innings, over);
        if (balls.stream().filter(Ball::legal).count() < 6) return; // the over is not finished yet
        List<PredictionRepository.Pending> pending = repo.pending(matchId, innings, over);
        if (pending.isEmpty()) return;
        String actual = bucketOf(balls.stream().mapToInt(Ball::runs).sum());
        for (PredictionRepository.Pending p : pending) repo.score(p.id(), points(p.bucket(), actual));
        ws.publish(matchId, Map.of("type", "leaderboard", "matchId", matchId, "leaderboard", repo.leaderboard(matchId)));
    }
}
