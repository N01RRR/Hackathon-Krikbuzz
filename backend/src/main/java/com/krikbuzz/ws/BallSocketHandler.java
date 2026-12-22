package com.krikbuzz.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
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
 * /ws?matchId=demo&since=42. On connect the client first receives every ball after "since", in order,
 * then live balls. A ball can arrive twice around the handover, so clients ignore seq <= lastSeq.
 */
@Component
public class BallSocketHandler extends TextWebSocketHandler {
    private final BallStore store;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<WebSocketSession, String> sessions = new ConcurrentHashMap<>();

    public BallSocketHandler(BallStore store) {
        this.store = store;
        store.onBall(this::broadcast);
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
        for (Ball b : store.since(matchId, since)) send(session, b);
        sessions.put(session, matchId);
    }

    @Override
    public void afterConnectionClosed(
            @NonNull WebSocketSession session, @NonNull CloseStatus status) {
        sessions.remove(session);
    }

    private synchronized void broadcast(Ball ball) {
        sessions.forEach((s, matchId) -> {
            if (matchId.equals(ball.matchId())) send(s, ball);
        });
    }

    private void send(WebSocketSession session, Ball ball) {
        try {
            synchronized (session) {
                session.sendMessage(
                        new TextMessage(Objects.requireNonNull(mapper.writeValueAsString(ball))));
            }
        } catch (IOException e) {
            sessions.remove(session);
        }
    }
}
