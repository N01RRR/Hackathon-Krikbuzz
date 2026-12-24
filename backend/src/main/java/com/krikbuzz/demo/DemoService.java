package com.krikbuzz.demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.chat.ChatStore;
import com.krikbuzz.history.HistoryRepository;
import com.krikbuzz.match.Ball;
import com.krikbuzz.match.BallStore;
import com.krikbuzz.match.MatchSummary;
import com.krikbuzz.ws.BallSocketHandler;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Replays matches stored in the database: the built-in demo, then saved completed matches, one after another.
 * What is playing and since when is kept in the database and timed by the server clock, so every visitor sees
 * the same ball, also after a restart. Each replay has a fresh chat and leaderboard.
 */
@Service
public class DemoService {
    public static final String ID = "demo";
    private static final Logger log = LoggerFactory.getLogger(DemoService.class);

    /** Longer formats would take hours to replay. */
    private static final int MAX_OVERS = 20;

    private record Replay(String source, List<Ball> balls, MatchSummary.Team home, MatchSummary.Team away,
                          int maxOvers, String result, DemoClock clock) {
    }

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final HistoryRepository history;
    private final BallStore store;
    private final ChatStore chat;
    private final BallSocketHandler socket;

    private Replay replay;
    private long startedAt;
    private boolean warned;
    private volatile MatchSummary current;

    public DemoService(JdbcTemplate jdbc, ObjectMapper mapper, HistoryRepository history, BallStore store,
                       ChatStore chat, BallSocketHandler socket) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.history = history;
        this.store = store;
        this.chat = chat;
        this.socket = socket;
    }

    /** Empty until there is something to replay (run supabase/005_demo.sql and 006_demo_rotation.sql). */
    public Optional<MatchSummary> match() {
        return Optional.ofNullable(current);
    }

    @Scheduled(initialDelay = 2000, fixedDelay = 1000)
    void tick() {
        try {
            advance(System.currentTimeMillis() / 1000);
        } catch (Exception e) {
            if (!warned) log.warn("Demo match unavailable (did you run 005 and 006 in supabase/?): {}", e.getMessage());
            warned = true;
        }
    }

    synchronized void advance(long now) {
        if (replay == null) resume();
        if (replay == null || now >= startedAt + replay.clock().length()) startNext(now);
        if (replay == null) return;
        if (store.cycle(ID) != startedAt) {
            // Predictions made before this replay started belong to an earlier one.
            jdbc.update("delete from predictions where match_id = ? and created_at < ?", ID, new Timestamp(startedAt * 1000));
            chat.clear(ID);
            store.reset(ID, startedAt);
            socket.publish(ID, Map.of("type", "cycle", "cycle", startedAt));
        }
        long elapsed = now - startedAt;
        int due = replay.clock().ballsDue(elapsed);
        for (int i = store.count(ID); i < due; i++) store.addIfNew(ID + "|" + startedAt + "|" + i, replay.balls().get(i));
        current = summary(replay.balls().subList(0, due), replay.clock().phase(elapsed));
    }

    /** After a restart, carry on with what was playing. */
    private void resume() {
        jdbc.query("select source_id, started_at from demo_state where id = 1", rs -> {
            String source = rs.getString("source_id");
            long since = rs.getLong("started_at");
            load(source).ifPresent(r -> {
                replay = r;
                startedAt = since;
            });
        });
    }

    /** Takes the next replayable match after the one that just ended, going round in a fixed order. */
    private void startNext(long now) {
        List<String> order = new ArrayList<>();
        order.add(ID);
        order.addAll(history.ids());
        String last = replay != null ? replay.source()
                : jdbc.queryForList("select source_id from demo_state where id = 1", String.class).stream().findFirst().orElse(null);
        int from = last == null ? -1 : order.indexOf(last);
        // The last one may have been removed from the archive: continue with the next id after it.
        if (from < 0 && last != null) from = (int) order.stream().skip(1).filter(id -> id.compareTo(last) < 0).count();
        for (int step = 1; step <= order.size(); step++) {
            Optional<Replay> next = load(order.get((from + step) % order.size()));
            if (next.isEmpty()) continue;
            if (jdbc.update("update demo_state set source_id = ?, started_at = ? where id = 1", next.get().source(), now) == 0)
                jdbc.update("insert into demo_state (id, source_id, started_at) values (1, ?, ?)", next.get().source(), now);
            replay = next.get();
            startedAt = now;
            return;
        }
    }

    /** Empty when that match cannot be replayed: missing, too long, or without ball-by-ball for both innings. */
    private Optional<Replay> load(String source) {
        try {
            List<Ball> balls = new ArrayList<>();
            MatchSummary.Team home, away;
            int maxOvers;
            String result = null;
            if (ID.equals(source)) {
                for (String json : jdbc.queryForList("select data_json from demo_balls order by seq", String.class))
                    balls.add(mapper.readValue(json, Ball.class));
                Map<String, Object> m = jdbc.queryForMap("select home_json, away_json, max_overs from demo_match where id = 'demo'");
                home = mapper.readValue(String.valueOf(m.get("home_json")), MatchSummary.Team.class);
                away = mapper.readValue(String.valueOf(m.get("away_json")), MatchSummary.Team.class);
                maxOvers = ((Number) m.get("max_overs")).intValue();
            } else {
                MatchSummary m = history.find(source).orElse(null);
                if (m == null || m.maxOvers() == null || m.maxOvers() > MAX_OVERS) return Optional.empty();
                for (Ball b : history.balls(source)) {
                    if (b.innings() > 2 || b.teamId() == null) continue;
                    balls.add(new Ball(b.type(), 0, ID, b.innings(), b.teamId(), b.over(), b.ballInOver(), b.ball(),
                            b.runs(), b.batRuns(), b.legal(), b.wicket(), b.four(), b.six(), b.label(), b.batter(),
                            b.bowler(), b.line()));
                }
                home = m.home();
                away = m.away();
                maxOvers = m.maxOvers();
                result = m.note();
            }
            int first = (int) balls.stream().filter(b -> b.innings() == 1).count();
            if (first == 0 || first == balls.size()) return Optional.empty();
            return Optional.of(new Replay(source, balls, home, away, maxOvers, result, new DemoClock(first, balls.size())));
        } catch (Exception e) {
            log.warn("Cannot replay {}: {}", source, e.getMessage());
            return Optional.empty();
        }
    }

    private MatchSummary summary(List<Ball> bowled, DemoClock.Phase phase) {
        List<MatchSummary.Score> scores = new ArrayList<>();
        int first = 0, second = 0, secondWickets = 0;
        long chasing = 0;
        for (int innings = 1; innings <= 2; innings++) {
            int n = innings;
            List<Ball> list = bowled.stream().filter(b -> b.innings() == n).toList();
            if (list.isEmpty()) continue;
            int runs = list.stream().mapToInt(Ball::runs).sum();
            int wickets = (int) list.stream().filter(Ball::wicket).count();
            int legal = (int) list.stream().filter(Ball::legal).count();
            scores.add(new MatchSummary.Score(list.get(0).teamId(), innings, runs, wickets, legal / 6 + (legal % 6) / 10.0));
            if (innings == 1) first = runs;
            else {
                chasing = list.get(0).teamId();
                second = runs;
                secondWickets = wickets;
            }
        }
        String status = switch (phase) {
            case STARTING -> "Starting soon";
            case FIRST -> "1st Innings";
            case BREAK -> "Innings Break";
            case SECOND -> "2nd Innings";
            case FINISHED -> "Finished";
        };
        boolean builtIn = ID.equals(replay.source());
        String note = (builtIn ? "Demo match, " : "Replay of a completed match, ") + replay.maxOvers() + " overs a side";
        if (phase == DemoClock.Phase.FINISHED) {
            if (!builtIn) note = replay.result() == null || replay.result().isBlank() ? "Replay finished" : replay.result();
            else {
                long batted = chasing;
                String chasers = replay.home().id() == batted ? replay.home().name() : replay.away().name();
                String defenders = replay.home().id() == batted ? replay.away().name() : replay.home().name();
                note = second > first ? chasers + " won by " + (5 - secondWickets) + " wickets"
                        : second < first ? defenders + " won by " + (first - second) + " runs" : "Match tied";
            }
        }
        return new MatchSummary(ID, true, status, note, "T" + replay.maxOvers(), replay.maxOvers(), "", replay.home(), replay.away(), scores);
    }
}
