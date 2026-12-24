package com.krikbuzz.ask;

import com.krikbuzz.ask.Intent.Topic;
import com.krikbuzz.match.Ball;
import com.krikbuzz.match.MatchSummary;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Builds every reply from the match data. An empty result means "we do not have that data": there is no
 * path that guesses. Filters the question asked for are either applied or the question is refused.
 */
final class MatchAnswers {
    private final MatchSummary match;
    private final List<Ball> balls;
    private final boolean live;

    MatchAnswers(MatchSummary match, List<Ball> balls, boolean live) {
        this.match = match;
        this.balls = balls;
        this.live = live;
    }

    List<String> players() {
        return balls.stream().flatMap(b -> java.util.stream.Stream.of(b.batter(), b.bowler()))
                .filter(MatchAnswers::realName).distinct().toList();
    }

    Optional<String> answer(String question, Intent in) {
        if (in.topic() == Topic.UNKNOWN || !supported(in) || !numbersUsed(question, in)) return Optional.empty();
        return switch (in.topic()) {
            case TEAMS -> Optional.of(match.home().name() + " vs " + match.away().name() + ".");
            case FORMAT -> Optional.ofNullable(blankToNull(match.type())).map(t -> "This is a " + t + " match.");
            case DATE -> date();
            case RESULT -> result();
            case SCORE -> score(in);
            case RUN_RATE -> runRate(in);
            case WICKETS -> wickets(in);
            case CHASE -> chase();
            default -> fromBalls(question, in);
        };
    }

    /** Refuses filters a topic cannot apply, so they are never silently dropped. */
    private static boolean supported(Intent in) {
        Set<Topic> scoreTopics = Set.of(Topic.SCORE, Topic.RUN_RATE, Topic.WICKETS);
        Set<Topic> noFilters = Set.of(Topic.TEAMS, Topic.FORMAT, Topic.DATE, Topic.RESULT, Topic.CHASE);
        boolean anyOvers = in.over() != null || in.toOver() != null || in.lastOvers() != null;
        if (noFilters.contains(in.topic()))
            return in.player() == null && in.bowler() == null && in.team() == null && in.innings() == null && !anyOvers;
        if (scoreTopics.contains(in.topic())) return in.player() == null && in.bowler() == null && !anyOvers;
        if (in.topic() == Topic.BATTER) return in.player() != null && in.bowler() == null;
        if (in.topic() == Topic.BOWLER) return in.bowler() != null || in.player() != null;
        if (in.topic() == Topic.MATCHUP) return in.player() != null && in.bowler() != null;
        if (Set.of(Topic.TOP_BATTER, Topic.TOP_BOWLER, Topic.MOST_SIXES, Topic.MOST_FOURS).contains(in.topic()))
            return in.player() == null && in.bowler() == null;
        if (in.topic() == Topic.OVERS)
            return in.player() == null && in.bowler() == null && (in.over() != null || in.lastOvers() != null);
        return true;
    }

    /** Every number typed in the question must be part of what we understood ("last 5", "over 12"...). */
    private boolean numbersUsed(String question, Intent in) {
        String q = question.toLowerCase(Locale.ROOT).replaceAll("\\bt-?(10|20)\\b", "");
        Set<Integer> used = Arrays.asList(in.innings(), in.over(), in.toOver(), in.lastOvers()).stream()
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Matcher m = Pattern.compile("\\d+").matcher(q);
        while (m.find()) if (m.group().length() > 3 || !used.contains(Integer.parseInt(m.group()))) return false;
        return true;
    }

    private Optional<String> date() {
        try {
            LocalDate d = LocalDate.parse(match.startsAt().substring(0, 10));
            return Optional.of("The match was scheduled to start on "
                    + d.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)) + " (UTC).");
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private Optional<String> result() {
        if (live) return Optional.of("The match is still in progress, so there is no result yet.");
        return Optional.ofNullable(blankToNull(match.note())).map(n -> "Result: " + n);
    }

    /** Provider totals for the teams asked about. In a live match with no team named, "current" means who is batting. */
    private List<MatchSummary.Score> scores(Intent in, boolean currentOnly) {
        Long team = null;
        if (in.team() != null) {
            team = teamId(in.team()).orElse(null);
            if (team == null) return List.of();
        } else if (currentOnly && live && in.innings() == null) {
            team = balls.isEmpty() ? null : last().teamId();
            if (team == null) return List.of();
        }
        Long wanted = team;
        Long inningsTeam = in.innings() == null ? null
                : balls.stream().filter(b -> b.innings() == in.innings()).map(Ball::teamId).filter(Objects::nonNull).findFirst().orElse(null);
        if (in.innings() != null && (inningsTeam == null || match.maxOvers() == null)) return List.of();
        List<MatchSummary.Score> out = match.scores().stream()
                .filter(s -> wanted == null || s.teamId() == wanted)
                .filter(s -> inningsTeam == null || s.teamId() == inningsTeam)
                .toList();
        // In multi-innings cricket the latest score of the batting side is the current one.
        return currentOnly && live && in.team() == null && in.innings() == null && out.size() > 1
                ? List.of(out.get(out.size() - 1)) : out;
    }

    private Optional<String> score(Intent in) {
        return lines(scores(in, false), s -> teamName(s.teamId()) + ": " + s.runs() + "/" + s.wickets()
                + " (" + s.overs() + " overs)");
    }

    private Optional<String> wickets(Intent in) {
        return lines(scores(in, true), s -> teamName(s.teamId()) + " have lost " + s.wickets() + " wicket"
                + (s.wickets() == 1 ? "" : "s"));
    }

    private Optional<String> runRate(Intent in) {
        return lines(scores(in, true).stream().filter(s -> legalBalls(s.overs()) > 0).toList(),
                s -> teamName(s.teamId()) + " run rate: " + two(s.runs() * 6.0 / legalBalls(s.overs()))
                        + " (" + s.runs() + " from " + s.overs() + " overs)");
    }

    /** Only for a live two-innings limited-overs chase whose target has not been revised. */
    private Optional<String> chase() {
        if (!live || match.maxOvers() == null || balls.isEmpty() || last().innings() != 2) return Optional.empty();
        String note = (match.note() + " " + match.status()).toLowerCase(Locale.ROOT);
        if (note.matches("(?s).*(d/l|dls|duckworth|reduced|revised|rain).*")) return Optional.empty();
        Long chasing = last().teamId();
        if (chasing == null || match.scores().size() != 2) return Optional.empty();
        MatchSummary.Score now = null, first = null;
        for (MatchSummary.Score s : match.scores()) {
            if (s.teamId() == chasing) now = s;
            else first = s;
        }
        if (now == null || first == null) return Optional.empty();
        int need = first.runs() + 1 - now.runs(), left = match.maxOvers() * 6 - legalBalls(now.overs());
        if (need <= 0 || left <= 0) return Optional.empty();
        return Optional.of("Target " + (first.runs() + 1) + ". " + teamName(chasing) + " need " + need + " from "
                + left + " balls, a required rate of " + two(need * 6.0 / left) + ".");
    }

    private Optional<String> fromBalls(String question, Intent in) {
        if (balls.isEmpty()) return Optional.empty();
        Long team = null;
        if (in.team() != null) {
            team = teamId(in.team()).orElse(null);
            if (team == null) return Optional.empty();
        }
        Long wantedTeam = team;
        // "team" means the batting side, except for bowling questions, where it means the bowlers' side.
        boolean bowling = in.topic() == Topic.TOP_BOWLER || in.topic() == Topic.BOWLER;
        List<Ball> filtered = balls.stream()
                .filter(b -> in.innings() == null || b.innings() == in.innings())
                .filter(b -> wantedTeam == null || (b.teamId() != null && b.teamId().equals(wantedTeam) != bowling))
                .toList();
        if (in.over() != null) {
            int to = in.toOver() == null ? in.over() : in.toOver();
            filtered = filtered.stream().filter(b -> b.over() >= in.over() && b.over() <= to).toList();
        }
        if (in.lastOvers() != null) {
            if (in.over() != null || in.lastOvers() < 1 || filtered.isEmpty()) return Optional.empty();
            Ball end = filtered.get(filtered.size() - 1);
            filtered = filtered.stream().filter(b -> b.innings() == end.innings() && b.over() > end.over() - in.lastOvers()).toList();
        }
        List<Ball> scope = filtered;
        if (scope.isEmpty()) return Optional.empty();
        String where = where(in);

        return switch (in.topic()) {
            case BATTER -> player(question, in.player(), scope, Ball::batter).map(p -> batting(p, scope, where));
            case BOWLER -> player(question, in.bowler() != null ? in.bowler() : in.player(), scope, Ball::bowler)
                    .map(p -> bowling(p, scope, where));
            case MATCHUP -> player(question, in.player(), scope, Ball::batter).flatMap(bat ->
                    player(question, in.bowler(), scope, Ball::bowler).flatMap(bowl -> {
                        List<Ball> faced = scope.stream().filter(b -> b.batter().equals(bat) && b.bowler().equals(bowl)).toList();
                        return faced.isEmpty() ? Optional.empty() : Optional.of(bat + " against " + bowl + where + ": "
                                + sum(faced, Ball::batRuns) + " runs from " + count(faced, Ball::legal) + " balls, "
                                + count(faced, Ball::four) + " fours, " + count(faced, Ball::six) + " sixes.");
                    }));
            case TOP_BATTER -> leader(scope, Ball::batter, Ball::batRuns, "Top scorer" + where, "runs");
            case TOP_BOWLER -> leader(scope, Ball::bowler, b -> b.wicket() ? 1 : 0, "Most wickets" + where,
                    "wickets (may include run-outs)");
            case MOST_SIXES -> leader(scope, Ball::batter, b -> b.six() ? 1 : 0, "Most sixes" + where, "sixes");
            case MOST_FOURS -> leader(scope, Ball::batter, b -> b.four() ? 1 : 0, "Most fours" + where, "fours");
            case EXTRAS -> byInnings(scope, l -> sum(l, b -> b.runs() - b.batRuns()) + " extras", where);
            case DOT_BALLS -> subject(question, in, scope, where, l -> count(l, b -> b.legal() && b.runs() == 0) + " dot balls");
            case BOUNDARIES -> subject(question, in, scope, where, l -> count(l, Ball::four) + " fours and " + count(l, Ball::six) + " sixes");
            case OVERS -> byInnings(scope, l -> sum(l, Ball::runs) + " runs, " + count(l, Ball::wicket) + " wickets ("
                    + (l.size() <= 12 ? l.stream().map(b -> b.ball() + " " + b.label()).collect(Collectors.joining(", "))
                    : l.size() + " deliveries") + ")", where);
            case LAST_WICKET -> {
                List<Ball> fallen = scope.stream().filter(Ball::wicket).toList();
                if (fallen.isEmpty()) yield Optional.empty();
                Ball w = fallen.get(fallen.size() - 1);
                yield Optional.of("The last wicket" + where + " fell at " + w.ball() + " in innings " + w.innings()
                        + ", with " + w.bowler() + " bowling to " + w.batter()
                        + ". I don't have how the batter got out.");
            }
            default -> Optional.empty();
        };
    }

    private Optional<String> subject(String question, Intent in, List<Ball> scope, String where,
                                     java.util.function.Function<List<Ball>, String> text) {
        if (in.player() != null && in.bowler() != null) return Optional.empty();
        if (in.player() == null && in.bowler() == null) return byInnings(scope, text, where);
        boolean asBowler = in.bowler() != null;
        java.util.function.Function<Ball, String> who = asBowler ? Ball::bowler : Ball::batter;
        return player(question, asBowler ? in.bowler() : in.player(), scope, who).map(p -> p + where + ": "
                + text.apply(scope.stream().filter(b -> who.apply(b).equals(p)).toList())
                + (asBowler ? " (bowling)." : "."));
    }

    private String batting(String name, List<Ball> scope, String where) {
        return each(scope.stream().filter(b -> b.batter().equals(name)).toList(), l -> {
            int runs = sum(l, Ball::batRuns), faced = count(l, Ball::legal);
            return name + where + ": " + runs + " runs from " + faced + " balls, " + count(l, Ball::four) + " fours, "
                    + count(l, Ball::six) + " sixes" + (faced > 0 ? ", strike rate " + two(runs * 100.0 / faced) : "");
        });
    }

    private String bowling(String name, List<Ball> scope, String where) {
        return each(scope.stream().filter(b -> b.bowler().equals(name)).toList(), l -> {
            int legal = count(l, Ball::legal), runs = sum(l, Ball::runs);
            return name + where + ": " + legal / 6 + "." + legal % 6 + " overs, " + runs + " runs (extras included), "
                    + count(l, Ball::wicket) + " wickets (may include run-outs)"
                    + (legal > 0 ? ", economy " + two(runs * 6.0 / legal) : "");
        });
    }

    /** One line per innings, so a Test player's two innings are never added together unlabelled. */
    private static String each(List<Ball> list, java.util.function.Function<List<Ball>, String> text) {
        Map<Integer, List<Ball>> by = list.stream().collect(Collectors.groupingBy(Ball::innings, java.util.TreeMap::new, Collectors.toList()));
        return by.entrySet().stream().map(e -> text.apply(e.getValue()) + (by.size() > 1 ? " (innings " + e.getKey() + ")" : "") + ".")
                .collect(Collectors.joining("\n"));
    }

    private Optional<String> byInnings(List<Ball> scope, java.util.function.Function<List<Ball>, String> text, String where) {
        Map<Integer, List<Ball>> by = scope.stream().collect(Collectors.groupingBy(Ball::innings, java.util.TreeMap::new, Collectors.toList()));
        return lines(new ArrayList<>(by.entrySet()), e -> {
            Long t = e.getValue().get(0).teamId();
            return "Innings " + e.getKey() + (t == null ? "" : " (" + teamName(t) + " batting)") + where + ": " + text.apply(e.getValue());
        });
    }

    private static Optional<String> leader(List<Ball> scope, java.util.function.Function<Ball, String> who,
                                           ToIntFunction<Ball> value, String title, String unit) {
        Map<String, Integer> totals = new LinkedHashMap<>();
        for (Ball b : scope) if (realName(who.apply(b))) totals.merge(who.apply(b), value.applyAsInt(b), Integer::sum);
        int best = totals.values().stream().max(Comparator.naturalOrder()).orElse(0);
        if (best == 0) return Optional.empty();
        String names = totals.entrySet().stream().filter(e -> e.getValue() == best).map(Map.Entry::getKey)
                .collect(Collectors.joining(", "));
        return Optional.of(title + ": " + names + " with " + best + " " + unit + ".");
    }

    /**
     * Finds the one player meant. The name must actually appear in the question, so the AI cannot swap in
     * someone else, and a surname shared by two players matches neither.
     */
    private static Optional<String> player(String question, String named, List<Ball> scope,
                                           java.util.function.Function<Ball, String> who) {
        if (named == null) return Optional.empty();
        List<String> asked = words(question), want = words(named);
        List<String> found = scope.stream().map(who).filter(MatchAnswers::realName).distinct()
                .filter(n -> words(n).containsAll(want) || n.equalsIgnoreCase(named))
                .filter(n -> words(n).stream().anyMatch(w -> w.length() > 2 && asked.contains(w)))
                .toList();
        return found.size() == 1 ? Optional.of(found.get(0)) : Optional.empty();
    }

    private static List<String> words(String s) {
        return Arrays.stream(s.toLowerCase(Locale.ROOT).replaceAll("['’]s\\b", "").split("[^\\p{L}]+"))
                .filter(w -> !w.isEmpty()).toList();
    }

    private static String where(Intent in) {
        String s = in.innings() != null ? " in innings " + in.innings() : "";
        if (in.over() != null) s += in.toOver() == null || in.toOver().equals(in.over())
                ? ", over " + in.over() : ", overs " + in.over() + " to " + in.toOver();
        if (in.lastOvers() != null) s += ", last " + in.lastOvers() + " over(s)";
        return s;
    }

    private Optional<Long> teamId(String name) {
        for (MatchSummary.Team t : List.of(match.home(), match.away()))
            if (t.name().equalsIgnoreCase(name) || t.code().equalsIgnoreCase(name)) return Optional.of(t.id());
        return Optional.empty();
    }

    private String teamName(long id) {
        return id == match.home().id() ? match.home().name() : id == match.away().id() ? match.away().name() : "Team " + id;
    }

    private Ball last() {
        return balls.stream().max(Comparator.comparingInt(Ball::innings).thenComparingInt(Ball::over)
                .thenComparingInt(Ball::ballInOver)).orElseThrow();
    }

    private static <T> Optional<String> lines(List<T> items, java.util.function.Function<T, String> text) {
        return items.isEmpty() ? Optional.empty()
                : Optional.of(items.stream().map(i -> text.apply(i) + ".").collect(Collectors.joining("\n")));
    }

    private static boolean realName(String n) {
        return n != null && !n.isBlank() && !n.equals("Unknown player") && !n.matches("Player \\d*");
    }

    private static int legalBalls(double overs) {
        int whole = (int) overs;
        return whole * 6 + (int) Math.round((overs - whole) * 10);
    }

    private static int sum(List<Ball> l, ToIntFunction<Ball> f) {
        return l.stream().mapToInt(f).sum();
    }

    private static int count(List<Ball> l, Predicate<Ball> p) {
        return (int) l.stream().filter(p).count();
    }

    private static String two(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
