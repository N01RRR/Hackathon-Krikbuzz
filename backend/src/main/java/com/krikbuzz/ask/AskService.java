package com.krikbuzz.ask;

import com.krikbuzz.feed.LiveFeedService;
import com.krikbuzz.history.HistoryRepository;
import com.krikbuzz.match.Ball;
import com.krikbuzz.match.BallStore;
import com.krikbuzz.match.MatchSummary;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class AskService {
    public static final String NO_DATA = "I don't have the data for that particular question.";
    static final String AI_BUSY = "I can't process that question right now. Try again in a minute, "
            + "or ask about the score, run rate, wickets or top scorer.";

    /** answered is false for both "no data" and "AI unavailable". */
    public record Answer(String answer, boolean answered) {
    }

    private final LiveFeedService feed;
    private final BallStore store;
    private final HistoryRepository history;
    private final AiIntentClient ai;

    /** Remembers how recent questions were understood (not their answers), so repeats cost no AI requests. */
    private final Map<String, Intent> understood = Collections.synchronizedMap(new LinkedHashMap<>(16, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Intent> eldest) {
            return size() > 500;
        }
    });

    public AskService(LiveFeedService feed, BallStore store, HistoryRepository history, AiIntentClient ai) {
        this.feed = feed;
        this.store = store;
        this.history = history;
        this.ai = ai;
    }

    /** Empty when there is no such match, live or archived. */
    public Optional<Answer> ask(String matchId, String question) {
        MatchSummary match = feed.match(matchId).orElse(null);
        boolean live = match != null && match.live() && !"Finished".equals(match.status());
        List<Ball> balls;
        if (live) {
            balls = new ArrayList<>(store.since(matchId, 0));
            balls.sort(Comparator.comparingInt(Ball::innings).thenComparingInt(Ball::over).thenComparingInt(Ball::ballInOver));
        } else {
            MatchSummary saved = history.find(matchId).orElse(null);
            if (saved != null) {
                match = saved;
                balls = history.balls(matchId);
            } else if (match != null) {
                balls = store.since(matchId, 0);
            } else {
                return Optional.empty();
            }
        }
        MatchAnswers answers = new MatchAnswers(match, balls, live);

        Intent intent = QuickMatcher.match(question).orElse(null);
        if (intent == null) {
            String key = matchId + "|" + question.toLowerCase().trim();
            intent = understood.get(key);
            if (intent == null) {
                intent = ai.classify(question, List.of(match.home().name(), match.away().name()), answers.players()).orElse(null);
                if (intent == null) return Optional.of(new Answer(AI_BUSY, false));
                understood.put(key, intent);
            }
        }
        String suffix = live && !balls.isEmpty()
                ? "\n(Live, as of ball " + balls.get(balls.size() - 1).ball() + ", innings " + balls.get(balls.size() - 1).innings() + ")" : "";
        return Optional.of(answers.answer(question, intent)
                .map(text -> new Answer(text + suffix, true))
                .orElse(new Answer(NO_DATA, false)));
    }
}
