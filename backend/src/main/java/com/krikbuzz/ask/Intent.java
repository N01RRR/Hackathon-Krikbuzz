package com.krikbuzz.ask;

/**
 * What the fan is asking, never what the answer is. The AI (or the built-in matcher) only fills this in;
 * every number in the reply is worked out by {@link MatchAnswers} from the stored match data.
 */
public record Intent(Topic topic, String player, String bowler, String team, Integer innings,
                     Integer over, Integer toOver, Integer lastOvers) {

    public enum Topic {
        SCORE, RESULT, TEAMS, FORMAT, DATE, RUN_RATE, CHASE, WICKETS, EXTRAS, BOUNDARIES, DOT_BALLS,
        BATTER, BOWLER, MATCHUP, TOP_BATTER, TOP_BOWLER, MOST_SIXES, MOST_FOURS, OVERS, LAST_WICKET, UNKNOWN
    }

    public static Intent of(Topic topic) {
        return new Intent(topic, null, null, null, null, null, null, null);
    }

    public static Intent unknown() {
        return of(Topic.UNKNOWN);
    }
}
