package com.krikbuzz.prediction;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** All SQL for the predictions table. A unique key allows one prediction per fan per over. */
@Repository
public class PredictionRepository {
    public record Pending(UUID id, String bucket) {
    }

    private final JdbcTemplate jdbc;

    public PredictionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Throws DuplicateKeyException when this fan already predicted this over. */
    public void insert(String matchId, UUID userId, int innings, int over, String bucket) {
        jdbc.update("insert into predictions (id, match_id, user_id, innings_no, over_no, bucket) values (?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), matchId, userId, innings, over, bucket);
    }

    public List<Pending> pending(String matchId, int innings, int over) {
        return jdbc.query("select id, bucket from predictions where match_id = ? and innings_no = ? and over_no = ? "
                        + "and points is null",
                (rs, i) -> new Pending(rs.getObject("id", UUID.class), rs.getString("bucket")), matchId, innings, over);
    }

    public void score(UUID id, int points) {
        jdbc.update("update predictions set points = ?, scored_at = ? where id = ? and points is null",
                points, Timestamp.from(Instant.now()), id);
    }

    public List<Map<String, Object>> mine(String matchId, UUID userId) {
        return jdbc.query("select innings_no, over_no, bucket, points from predictions where match_id = ? and user_id = ? "
                        + "order by innings_no, over_no",
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("innings", rs.getInt("innings_no"));
                    m.put("over", rs.getInt("over_no"));
                    m.put("bucket", rs.getString("bucket"));
                    int pts = rs.getInt("points");
                    m.put("points", rs.wasNull() ? null : pts);
                    return m;
                }, matchId, userId);
    }

    /** Fans ranked by points. Fans with equal points share the same rank. */
    public List<Map<String, Object>> leaderboard(String matchId) {
        List<Map<String, Object>> rows = jdbc.query(
                "select u.id as user_id, coalesce(u.username, u.name) as name, u.uid as uid, u.avatar_v as avatar_v, coalesce(sum(p.points), 0) as total, count(*) as made, "
                        + "sum(case when p.points = 10 then 1 else 0 end) as right_ones "
                        + "from predictions p join app_users u on u.id = p.user_id where p.match_id = ? "
                        + "group by u.id, u.username, u.name, u.uid, u.avatar_v order by total desc, made desc, name limit 100",
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("userId", rs.getObject("user_id", UUID.class).toString());
                    m.put("name", rs.getString("name"));
                    m.put("uid", rs.getLong("uid"));
                    long avatar = rs.getLong("avatar_v");
                    m.put("avatar", rs.wasNull() ? null : avatar);
                    m.put("points", rs.getLong("total"));
                    m.put("predictions", rs.getLong("made"));
                    m.put("correct", rs.getLong("right_ones"));
                    return m;
                }, matchId);
        List<Map<String, Object>> out = new ArrayList<>();
        long prevPoints = -1;
        int rank = 0;
        for (int i = 0; i < rows.size(); i++) {
            long pts = (Long) rows.get(i).get("points");
            if (pts != prevPoints) rank = i + 1;
            prevPoints = pts;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("rank", rank);
            m.putAll(rows.get(i));
            out.add(m);
        }
        return out;
    }
}
