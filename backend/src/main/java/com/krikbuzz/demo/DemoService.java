package com.krikbuzz.demo;

import com.krikbuzz.chat.ChatStore;
import com.krikbuzz.cluster.Cluster;
import com.krikbuzz.match.Ball;
import com.krikbuzz.match.BallStore;
import com.krikbuzz.match.MatchSummary;
import com.krikbuzz.ws.BallSocketHandler;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * The always-live demo match: simulated T20s, one after another, a ball every 2.5 seconds with no pauses.
 * It has its own thread, so a slow cricket API cannot hold it up. Each match has a fresh chat and leaderboard.
 */
@Service
public class DemoService {
    public static final String ID = "demo";
    private static final long BALL_MS = 2500;
    private static final Logger log = LoggerFactory.getLogger(DemoService.class);

    private final JdbcTemplate jdbc;
    private final BallStore store;
    private final ChatStore chat;
    private final BallSocketHandler socket;
    private final boolean auto;
    private final Cluster cluster;
    private final Random random = new Random();
    private ScheduledExecutorService timer;

    public DemoService(JdbcTemplate jdbc, BallStore store, ChatStore chat, BallSocketHandler socket,
                       @Value("${demo.auto:true}") boolean auto, Cluster cluster) {
        this.cluster = cluster;
        this.jdbc = jdbc;
        this.store = store;
        this.chat = chat;
        this.socket = socket;
        this.auto = auto;
    }

    @PostConstruct
    void start() {
        if (!auto) return;
        timer = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "demo-simulator");
            t.setDaemon(true);
            return t;
        });
        timer.scheduleAtFixedRate(() -> {
            try {
                if (cluster.leader()) bowlNext();
            } catch (Exception e) {
                log.warn("Demo ball failed (did you run 009_live_storage.sql?): {}", e.getMessage());
            }
        }, BALL_MS, BALL_MS, TimeUnit.MILLISECONDS);
    }

    @PreDestroy
    void stop() {
        if (timer != null) timer.shutdownNow();
    }

    public Optional<MatchSummary> match() {
        return Optional.of(summary(store.since(ID, 0)));
    }

    /** Bowls one ball, starting a new match first if the last one is over. Used by the timer and "simulate". */
    public synchronized Optional<Ball> bowlNext() {
        List<Ball> balls = store.since(ID, 0);
        Optional<Ball> next = Simulator.next(balls, random);
        if (store.cycle(ID) == 0 || next.isEmpty()) {
            newMatch();
            balls = List.of();
            next = Simulator.next(balls, random);
        }
        // The key is the position in the match, so the same delivery cannot be stored twice.
        Optional<Ball> bowled = store.addIfNew(store.cycle(ID) + "|" + balls.size(), next.orElseThrow());
        return bowled;
    }

    /** Admin "simulate". An instance that is not the leader asks the leader, and waits for the ball. */
    public Optional<Ball> simulate() {
        if (cluster.leader()) return bowlNext();
        long before = store.lastSeq(ID);
        cluster.send("{\"simulate\":true}");
        for (int i = 0; i < 30 && store.lastSeq(ID) == before; i++) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return store.lastSeq(ID) == before ? Optional.empty() : store.last(ID);
    }

    private void newMatch() {
        long cycle = Math.max(System.currentTimeMillis() / 1000, store.cycle(ID) + 1);
        // Predictions made before this match belong to an earlier one.
        jdbc.update("delete from predictions where match_id = ? and created_at < ?", ID, new Timestamp(cycle * 1000));
        chat.clear(ID);
        store.startMatch(ID, cycle);
        socket.publishNewMatch(ID);
    }

    private MatchSummary summary(List<Ball> balls) {
        List<MatchSummary.Score> scores = new ArrayList<>();
        for (int n = 1; n <= 2; n++) {
            List<Ball> list = Simulator.innings(balls, n);
            if (list.isEmpty()) continue;
            int legal = (int) list.stream().filter(Ball::legal).count();
            int wickets = (int) list.stream().filter(Ball::wicket).count();
            scores.add(new MatchSummary.Score(list.get(0).teamId(), n, Simulator.runs(list), wickets,
                    legal / 6 + (legal % 6) / 10.0));
        }
        List<Ball> first = Simulator.innings(balls, 1);
        List<Ball> second = Simulator.innings(balls, 2);
        String status = balls.isEmpty() ? "Starting soon" : "1st Innings";
        String note = "Simulated match, " + Simulator.OVERS + " overs a side";
        if (!second.isEmpty()) {
            status = "2nd Innings";
            int target = Simulator.runs(first) + 1;
            if (Simulator.finished(second, target)) {
                status = "Finished";
                int chased = Simulator.runs(second);
                long wickets = second.stream().filter(Ball::wicket).count();
                note = chased >= target ? Simulator.AWAY.name() + " won by " + (10 - wickets) + " wickets"
                        : chased < target - 1 ? Simulator.HOME.name() + " won by " + (target - 1 - chased) + " runs"
                        : "Match tied";
            }
        } else if (!first.isEmpty() && Simulator.finished(first, 0)) {
            status = "Innings Break";
        }
        return new MatchSummary(ID, true, status, note, "T" + Simulator.OVERS, Simulator.OVERS, "",
                Simulator.HOME, Simulator.AWAY, scores);
    }
}
