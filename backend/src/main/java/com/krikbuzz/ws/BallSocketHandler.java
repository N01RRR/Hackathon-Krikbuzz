package com.krikbuzz.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.chat.ChatMessage;
import com.krikbuzz.chat.ChatStore;
import com.krikbuzz.cluster.Cluster;
import com.krikbuzz.match.Ball;
import com.krikbuzz.match.BallStore;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * /ws?matchId=123&since=42. On connect the client first receives every ball after "since", in order,
 * then live messages. A ball can arrive twice around the handover, so clients ignore seq <= lastSeq.
 * Other message types (for example "leaderboard") are sent with publish().
 */
@Component
public class BallSocketHandler extends TextWebSocketHandler {
    private static final String SENT = "lastSeqSent";
    private final BallStore store;
    private final Cluster cluster;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<WebSocketSession, String> sessions = new ConcurrentHashMap<>();

    private final ChatStore chat;

    public BallSocketHandler(BallStore store, ChatStore chat, Cluster cluster) {
        this.cluster = cluster;
        this.store = store;
        this.chat = chat;
        store.onBall(ball -> publish(ball.matchId(), ball));
    }

    @Override
    public synchronized void afterConnectionEstablished(@NonNull WebSocketSession session)
            throws Exception {
        URI uri = session.getUri();
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        if (uri != null) {
            params = UriComponentsBuilder.fromUri(uri).build().getQueryParams();
        }
        String matchId = params.getFirst("matchId") == null ? "demo" : params.getFirst("matchId");
        long since = params.getFirst("since") == null ? 0 : Long.parseLong(params.getFirst("since"));
        // The demo plays match after match. A "cycle" message before the current match's first ball tells the
        // page to drop the older ones. Ball numbers never restart, so "since" works across matches.
        long cycle = store.cycle(matchId);
        long first = store.firstSeq(matchId);
        boolean marked = cycle == 0;
        long sent = since;
        for (Ball ball : store.since(matchId, since)) {
            if (!marked && ball.seq() >= first) {
                send(session, newMatch(cycle, first));
                marked = true;
            }
            send(session, ball);
            sent = ball.seq();
        }
        if (!marked) send(session, newMatch(cycle, first));
        session.getAttributes().put(SENT, sent);
        for (ChatMessage m : chat.recent(matchId)) send(session, m); // clients drop ids they already have
        sessions.put(session, matchId);
    }

    @Override
    public void afterConnectionClosed(
            @NonNull WebSocketSession session, @NonNull CloseStatus status) {
        sessions.remove(session);
    }

    /** Sends one JSON message to every fan watching the match, on this instance and on the others. */
    public void publish(String matchId, Object message) {
        publishLocal(matchId, message);
        if (!cluster.enabled()) return;
        try {
            cluster.send(mapper.writeValueAsString(
                    Map.of("matchId", matchId, "cycle", store.cycle(matchId), "data", message)));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Only the fans connected to this instance. */
    public synchronized void publishLocal(String matchId, Object message) {
        sessions.forEach((s, id) -> {
            if (!id.equals(matchId)) return;
            if (message instanceof Ball ball) {
                // Already included in this fan's replay: do not send it twice.
                if (s.getAttributes().get(SENT) instanceof Long sent && ball.seq() <= sent) return;
                s.getAttributes().put(SENT, ball.seq());
            }
            send(s, message);
        });
    }

    /** Tells everyone watching that the demo has started its next match. */
    public void publishNewMatch(String matchId) {
        publish(matchId, newMatch(store.cycle(matchId), store.firstSeq(matchId)));
    }

    private static Map<String, Object> newMatch(long cycle, long firstSeq) {
        return Map.of("type", "cycle", "cycle", cycle, "firstSeq", firstSeq);
    }

    public boolean watched(String matchId) {
        if (hasViewers(matchId)) return true;
        try {
            return cluster.watchedAnywhere(matchId);
        } catch (Exception e) {
            return false;
        }
    }

    public boolean hasViewers(String matchId) {
        return sessions.containsValue(matchId);
    }

    private void send(WebSocketSession session, Object message) {
        try {
            synchronized (session) {
                session.sendMessage(
                        new TextMessage(Objects.requireNonNull(mapper.writeValueAsString(message))));
            }
        } catch (IOException e) {
            sessions.remove(session);
        }
    }
}
