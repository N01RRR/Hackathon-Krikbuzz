package com.krikbuzz.match;

import java.util.List;

public record MatchSummary(String id, boolean live, String status, String note, String type, Integer maxOvers,
                           String startsAt, Team home, Team away, List<Score> scores) {
    public record Team(long id, String code, String name) {
    }

    public record Score(long teamId, int innings, int runs, int wickets, double overs) {
    }
}
