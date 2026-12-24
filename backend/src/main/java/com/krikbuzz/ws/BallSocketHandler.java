package com.krikbuzz.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.chat.ChatMessage;
import com.krikbuzz.chat.ChatStore;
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
    private final BallStore store;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<WebSocketSession, String> sessions = new ConcurrentHashMap<>();

    private final ChatStore chat;

    public BallSocketHandler(BallStore store, ChatStore chat) {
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
        long cycle = store.cycle(matchId);
        if (cycle != 0) {
            // A looping match: say which replay this is and send it from the start, as old numbers may repeat.
            send(session, Map.of("type", "cycle", "cycle", cycle));
            since = 0;
        }
        for (Ball b : store.since(matchId, since)) send(session, b);
        for (ChatMessage m : chat.recent(matchId)) send(session, m); // clients drop ids they already have
        sessions.put(session, matchId);
    }

    @Override
    public void afterConnectionClosed(
            @NonNull WebSocketSession session, @NonNull CloseStatus status) {
        sessions.remove(session);
    }

    /** Sends one JSON message to every fan watching the match. */
    public synchronized void publish(String matchId, Object message) {
        sessions.forEach((s, id) -> {
            if (id.equals(matchId)) send(s, message);
        });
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
