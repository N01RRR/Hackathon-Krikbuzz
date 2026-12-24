package com.krikbuzz.history;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.match.Ball;
import com.krikbuzz.match.MatchSummary;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Completed matches and all their deliveries, kept in Postgres so they stay available after the provider moves on. */
@Repository
public class HistoryRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public HistoryRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public boolean exists(String id) {
        Integer n = jdbc.queryForObject("select count(*) from history_matches where id = ?", Integer.class, id);
        return n != null && n > 0;
    }

    /** Saves the match and every ball in one transaction. Throws DuplicateKeyException if it is already saved. */
    @Transactional
    public void save(MatchSummary m, List<Ball> balls) {
        jdbc.update("insert into history_matches (id, starts_at, search_text, summary_json, ball_count) values (?, ?, ?, ?, ?)",
                m.id(), startsAt(m), searchText(m), write(m), balls.size());
        jdbc.batchUpdate("insert into history_balls (match_id, seq, data_json) values (?, ?, ?)", balls, 200,
                (ps, b) -> {
                    ps.setString(1, m.id());
                    ps.setLong(2, b.seq());
                    ps.setString(3, write(b));
                });
    }

    /** Newest first. The query matches team names, the result text, the format and the id. */
    public List<MatchSummary> list(String query, int limit, int offset) {
        return jdbc.query("select summary_json from history_matches where search_text like ? escape '\\' "
                        + "order by starts_at desc nulls last, id desc limit ? offset ?",
                (rs, i) -> read(rs.getString(1), MatchSummary.class), like(query), limit, offset);
    }

    public long count(String query) {
        Long n = jdbc.queryForObject("select count(*) from history_matches where search_text like ? escape '\\'",
                Long.class, like(query));
        return n == null ? 0 : n;
    }

    public Optional<MatchSummary> find(String id) {
        return jdbc.query("select summary_json from history_matches where id = ?",
                (rs, i) -> read(rs.getString(1), MatchSummary.class), id).stream().findFirst();
    }

    public List<Ball> balls(String id) {
        return jdbc.query("select data_json from history_balls where match_id = ? order by seq",
                (rs, i) -> read(rs.getString(1), Ball.class), id);
    }

    private static String like(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    private static Timestamp startsAt(MatchSummary m) {
        try {
            return Timestamp.from(Instant.parse(m.startsAt()));
        } catch (Exception e) {
            return null;
        }
    }

    private static String searchText(MatchSummary m) {
        return String.join(" ", m.id(), m.home().name(), m.away().name(), m.home().code(), m.away().code(),
                m.note() == null ? "" : m.note(), m.type() == null ? "" : m.type()).toLowerCase(Locale.ROOT);
    }

    private String write(Object o) {
        try {
            return mapper.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private <T> T read(String json, Class<T> type) {
        try {
            return mapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
