package com.krikbuzz.ask;

import com.krikbuzz.ask.Intent.Topic;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Answers the most common questions without calling the AI, which saves the small free-tier allowance.
 * Each pattern must match the WHOLE question, so "top scorer in IPL history" is never treated as "top scorer".
 */
final class QuickMatcher {
    private static final Map<Pattern, Topic> PATTERNS = new LinkedHashMap<>();

    static {
        add("(what is |what's |whats )?(the )?(current )?score( now)?", Topic.SCORE);
        add("who (has )?won( the match)?|(what is |what was )?(the )?(match )?result", Topic.RESULT);
        add("who is playing|which teams are playing", Topic.TEAMS);
        add("(what is |what's |whats )?(the )?(current )?run ?rate", Topic.RUN_RATE);
        add("how many runs (are )?(needed|required)( to win)?|(what is |what's )?(the )?(target|required run ?rate)", Topic.CHASE);
        add("how many wickets (have )?(fallen|gone)", Topic.WICKETS);
        add("who is (the )?(top|highest) (run )?scorer", Topic.TOP_BATTER);
        add("who (has )?(taken|took|got) (the )?most wickets|who is (the )?(top|highest) wicket ?taker", Topic.TOP_BOWLER);
        add("who (has )?hit (the )?most sixes", Topic.MOST_SIXES);
        add("who (has )?hit (the )?most fours", Topic.MOST_FOURS);
    }

    private static void add(String regex, Topic topic) {
        PATTERNS.put(Pattern.compile(regex), topic);
    }

    static Optional<Intent> match(String question) {
        String q = question.toLowerCase().replaceAll("[?.!]+", "").replaceAll("\\s+", " ").trim();
        return PATTERNS.entrySet().stream().filter(e -> e.getKey().matcher(q).matches())
                .findFirst().map(e -> Intent.of(e.getValue()));
    }
}
