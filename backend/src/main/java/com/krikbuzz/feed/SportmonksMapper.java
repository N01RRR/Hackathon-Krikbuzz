package com.krikbuzz.feed;

import com.fasterxml.jackson.databind.JsonNode;
import com.krikbuzz.match.Ball;
import com.krikbuzz.match.MatchSummary;
import com.krikbuzz.match.MatchSummary.Score;
import com.krikbuzz.match.MatchSummary.Team;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Turns Sportmonks JSON into our own records. Written defensively: missing fields never throw. */
public final class SportmonksMapper {
    private SportmonksMapper() {
    }

    public record ParsedBall(String key, Ball ball) {
    }

    /** Sportmonks wraps includes as {"data": ...}. This unwraps either shape into a list. */
    public static List<JsonNode> items(JsonNode node) {
        List<JsonNode> out = new ArrayList<>();
        if (node == null || node.isMissingNode() || node.isNull()) return out;
        if (node.has("data")) node = node.get("data");
        if (node.isArray()) node.forEach(out::add);
        else if (node.isObject() && !node.isEmpty()) out.add(node);
        return out;
    }

    static JsonNode unwrap(JsonNode node) {
        return node != null && node.has("data") ? node.get("data") : node;
    }

    public static MatchSummary match(JsonNode f) {
        String type = f.path("type").asText("");
        List<Score> scores = new ArrayList<>();
        for (JsonNode r : items(f.path("runs"))) {
            scores.add(new Score(r.path("team_id").asLong(), r.path("inning").asInt(1), r.path("score").asInt(0),
                    r.path("wickets").asInt(0), r.path("overs").asDouble(0)));
        }
        return new MatchSummary(f.path("id").asText(), f.path("live").asBoolean(true), f.path("status").asText(""),
                f.path("note").asText(""), type, maxOvers(type), f.path("starting_at").asText(""),
                team(f.path("localteam"), f.path("localteam_id")), team(f.path("visitorteam"), f.path("visitorteam_id")),
                scores);
    }

    static Integer maxOvers(String type) {
        String t = type.toUpperCase(Locale.ROOT);
        if (t.contains("T10")) return 10;
        if (t.contains("T20")) return 20;
        if (t.contains("ODI") || t.contains("LIST A")) return 50;
        return null; // Tests and unknown formats: no over limit, so no predictions
    }

    static Team team(JsonNode node, JsonNode idNode) {
        JsonNode t = unwrap(node);
        String name = t == null ? "" : t.path("name").asText("");
        String code = t == null ? "" : t.path("code").asText("");
        long id = t != null && t.has("id") ? t.get("id").asLong() : idNode.asLong();
        if (name.isBlank()) name = "Team " + id;
        if (code.isBlank()) code = initials(name);
        return new Team(id, code, name);
    }

    static String initials(String name) {
        StringBuilder sb = new StringBuilder();
        for (String w : name.trim().split("\\s+")) if (!w.isEmpty() && sb.length() < 3) sb.append(Character.toUpperCase(w.charAt(0)));
        return sb.toString();
    }

    /** Every delivery of a fixture, oldest first. */
    public static List<ParsedBall> balls(String matchId, JsonNode fixture) {
        List<ParsedBall> out = new ArrayList<>();
        for (JsonNode b : items(fixture.path("balls"))) {
            ParsedBall p = ball(matchId, b);
            if (p != null) out.add(p);
        }
        out.sort((a, b) -> {
            int c = Integer.compare(a.ball().innings(), b.ball().innings());
            if (c != 0) return c;
            c = Integer.compare(a.ball().over(), b.ball().over());
            return c != 0 ? c : Integer.compare(a.ball().ballInOver(), b.ball().ballInOver());
        });
        return out;
    }

    static ParsedBall ball(String matchId, JsonNode b) {
        String ballText = b.path("ball").asText("");
        if (ballText.isBlank()) return null;
        BigDecimal n;
        try {
            n = new BigDecimal(ballText).setScale(1, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
        int over = n.intValue() + 1; // 1-based: 0.1 is over 1, ball 1
        int inOver = n.subtract(BigDecimal.valueOf(n.intValue())).movePointRight(1).intValue();

        String sb = b.path("scoreboard").asText("S1").replaceAll("\\D", "");
        int innings = sb.isEmpty() ? 1 : Integer.parseInt(sb);

        JsonNode s = b.path("score");
        String name = s.path("name").asText("");
        String lower = name.toLowerCase(Locale.ROOT);
        int runs = s.path("runs").asInt(0);
        boolean wide = truthy(s.path("wide")) || lower.contains("wide");
        boolean noBall = truthy(s.path("noball")) || lower.contains("no ball") || lower.contains("noball");
        boolean legal = !wide && !noBall;
        if (s.path("ball").isBoolean()) legal = s.path("ball").asBoolean();
        boolean wicket = s.path("is_wicket").asBoolean(false);
        boolean four = s.path("four").asBoolean(false);
        boolean six = s.path("six").asBoolean(false);
        boolean byes = truthy(s.path("bye")) || truthy(s.path("leg_bye"));
        int batRuns = wide || byes ? 0 : Math.max(0, runs - s.path("noball_runs").asInt(0));

        String batter = playerName(b.path("batsman"), b.path("batsman_id"));
        String bowler = playerName(b.path("bowler"), b.path("bowler_id"));
        String label = wicket ? "WICKET" : !name.isBlank() ? name : runs == 0 ? "no run" : runs + (runs == 1 ? " run" : " runs");
        String line = bowler + " to " + batter + ", " + label.toLowerCase(Locale.ROOT) + ".";

        String key = b.has("id") ? "id:" + b.get("id").asText() : "k:" + innings + "|" + n.toPlainString();
        Long teamId = b.has("team_id") && !b.get("team_id").isNull() ? b.get("team_id").asLong() : null;
        Ball ball = new Ball("ball", 0, matchId, innings, teamId, over, inOver, n.toPlainString(), runs, batRuns,
                legal, wicket, four, six, label, batter, bowler, line);
        return new ParsedBall(key, ball);
    }

    static boolean truthy(JsonNode n) {
        if (n == null || n.isMissingNode() || n.isNull()) return false;
        if (n.isBoolean()) return n.asBoolean();
        if (n.isNumber()) return n.asInt() > 0;
        String t = n.asText("");
        return t.equals("1") || t.equalsIgnoreCase("true");
    }

    static String playerName(JsonNode node, JsonNode idNode) {
        JsonNode p = unwrap(node);
        if (p != null && p.isObject()) {
            String full = p.path("fullname").asText("");
            if (!full.isBlank()) return full;
            String joined = (p.path("firstname").asText("") + " " + p.path("lastname").asText("")).trim();
            if (!joined.isBlank()) return joined;
        }
        return idNode.isMissingNode() || idNode.isNull() ? "Unknown player" : "Player " + idNode.asText();
    }
}
