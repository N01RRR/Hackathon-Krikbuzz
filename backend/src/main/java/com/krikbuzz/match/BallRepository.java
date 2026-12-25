package com.krikbuzz.match;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Every delivery, in the "balls" table. */
@Repository
public class BallRepository {
    record Row(String key, long cycle, Ball ball) {
    }

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

    public BallRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Recent matches and the demo, oldest ball first. */
    List<Row> load() {
        Timestamp since = Timestamp.from(Instant.now().minus(3, ChronoUnit.DAYS));
        return jdbc.query("select ball_key, cycle, data_json from balls where saved_at > ? or match_id = 'demo' "
                + "order by match_id, seq", (rs, i) -> {
            try {
                return new Row(rs.getString("ball_key"), rs.getLong("cycle"),
                        mapper.readValue(rs.getString("data_json"), Ball.class));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Unreadable ball in the database", e);
            }
        }, since);
    }

    void save(String key, long cycle, Ball b) {
        jdbc.update("insert into balls (match_id, seq, cycle, ball_key, data_json) values (?, ?, ?, ?, ?)",
                b.matchId(), b.seq(), cycle, key, json(b));
    }

    void update(Ball b) {
        jdbc.update("update balls set data_json = ? where match_id = ? and seq = ?", json(b), b.matchId(), b.seq());
    }

    void deleteBefore(String matchId, long seq) {
        jdbc.update("delete from balls where match_id = ? and seq < ?", matchId, seq);
    }

    private String json(Ball b) {
        try {
            return mapper.writeValueAsString(b);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
