package com.krikbuzz.demo;

import com.krikbuzz.match.Ball;
import com.krikbuzz.match.MatchSummary;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * Invents the next delivery of a T20. It keeps no state of its own: who is batting, the over and the
 * target are all worked out from the balls so far, so a restart carries on mid-over.
 */
final class Simulator {
    static final int OVERS = 20;
    static final MatchSummary.Team HOME = new MatchSummary.Team(1, "MI", "Mumbai Indians");
    static final MatchSummary.Team AWAY = new MatchSummary.Team(2, "CSK", "Chennai Super Kings");

    // Invented players, in batting order. The last five of each side also bowl.
    private static final List<String> HOME_PLAYERS = List.of("A. Mehta", "R. Nair", "S. Kulkarni", "V. Rao",
            "K. Bedi", "D. Shetty", "M. Joshi", "P. Gill", "H. Saini", "T. Dutta", "J. Fernandes");
    private static final List<String> AWAY_PLAYERS = List.of("N. Iyer", "G. Reddy", "B. Thomas", "Y. Chauhan",
            "L. Menon", "U. Pillai", "C. Bose", "E. Qureshi", "I. Sandhu", "O. Verma", "F. D'Souza");

    private Simulator() {
    }

    /** Empty once the match is over. */
    static Optional<Ball> next(List<Ball> match, Random random) {
        int innings = 1;
        List<Ball> current = innings(match, 1);
        if (finished(current, 0)) {
            int target = runs(current) + 1;
            innings = 2;
            current = innings(match, 2);
            if (finished(current, target)) return Optional.empty();
        }

        // Replay the innings to find who is on strike.
        int striker = 0, other = 1, coming = 2, legal = 0;
        for (Ball b : current) {
            if (b.wicket()) striker = coming++;
            else if (b.batRuns() % 2 == 1) {
                int t = striker;
                striker = other;
                other = t;
            }
            if (b.legal() && ++legal % 6 == 0) {
                int t = striker;
                striker = other;
                other = t;
            }
        }
        int over = legal / 6 + 1;
        int inOver = (int) current.stream().filter(b -> b.over() == over).count() + 1;

        MatchSummary.Team batting = innings == 1 ? HOME : AWAY;
        String batter = (innings == 1 ? HOME_PLAYERS : AWAY_PLAYERS).get(striker);
        String bowler = (innings == 1 ? AWAY_PLAYERS : HOME_PLAYERS).get(10 - (over - 1) % 5);

        int roll = random.nextInt(100);
        boolean wide = roll >= 98;
        boolean wicket = roll >= 93 && roll < 98;
        int off = roll < 35 ? 0 : roll < 68 ? 1 : roll < 76 ? 2 : roll < 77 ? 3 : roll < 88 ? 4 : roll < 93 ? 6 : 0;
        int runs = wide ? 1 : off;
        String label = wide ? "wide" : wicket ? "OUT" : off == 4 ? "FOUR" : off == 6 ? "SIX"
                : off == 0 ? "no run" : off == 1 ? "1 run" : off + " runs";
        return Optional.of(new Ball("ball", 0, DemoService.ID, innings, batting.id(), over, inOver,
                (over - 1) + "." + inOver, runs, wide ? 0 : off, !wide, wicket, off == 4, off == 6, label,
                batter, bowler, bowler + " to " + batter + ", " + label));
    }

    static List<Ball> innings(List<Ball> match, int innings) {
        return match.stream().filter(b -> b.innings() == innings).toList();
    }

    static int runs(List<Ball> balls) {
        return balls.stream().mapToInt(Ball::runs).sum();
    }

    /** All out, overs used up, or (target above 0) the chase is done. */
    static boolean finished(List<Ball> innings, int target) {
        return innings.stream().filter(Ball::wicket).count() >= 10
                || innings.stream().filter(Ball::legal).count() >= OVERS * 6L
                || (target > 0 && runs(innings) >= target);
    }
}
