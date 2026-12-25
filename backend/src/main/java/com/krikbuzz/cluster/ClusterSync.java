package com.krikbuzz.cluster;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.chat.ChatMessage;
import com.krikbuzz.chat.ChatStore;
import com.krikbuzz.demo.DemoService;
import com.krikbuzz.match.Ball;
import com.krikbuzz.match.BallStore;
import com.krikbuzz.ws.BallSocketHandler;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Applies what another instance published: update our memory, then tell our own WebSocket fans. */
@Component
public class ClusterSync {
    private static final Logger log = LoggerFactory.getLogger(ClusterSync.class);

    private final Cluster cluster;
    private final BallStore store;
    private final ChatStore chat;
    private final BallSocketHandler socket;
    private final DemoService demo;
    private final ObjectMapper mapper = new ObjectMapper();

    public ClusterSync(Cluster cluster, BallStore store, ChatStore chat, BallSocketHandler socket, DemoService demo) {
        this.cluster = cluster;
        this.store = store;
        this.chat = chat;
        this.socket = socket;
        this.demo = demo;
    }

    @PostConstruct
    void start() {
        cluster.start(this::receive, store::reload);
    }

    /** So the leader knows the demo has viewers, even when they are all on another instance. */
    @Scheduled(fixedDelay = 3000)
    void reportViewers() {
        try {
            if (socket.hasViewers(DemoService.ID)) cluster.markWatched(DemoService.ID);
        } catch (Exception e) {
            log.warn("Could not report viewers: {}", e.getMessage());
        }
    }

    void receive(String text) {
        try {
            JsonNode envelope = mapper.readTree(text);
            if (envelope.path("simulate").asBoolean()) {
                if (cluster.leader()) demo.bowlNext();
                return;
            }
            String matchId = envelope.path("matchId").asText();
            long cycle = envelope.path("cycle").asLong();
            JsonNode data = envelope.path("data");
            switch (data.path("type").asText()) {
                case "ball" -> ball(matchId, cycle, mapper.treeToValue(data, Ball.class));
                case "cycle" -> {
                    store.applyNewMatch(matchId, cycle, data.path("firstSeq").asLong());
                    chat.forget(matchId);
                    socket.publishLocal(matchId, data);
                }
                case "chat" -> {
                    chat.remember(mapper.treeToValue(data, ChatMessage.class));
                    socket.publishLocal(matchId, data);
                }
                case "commentary" -> {
                    store.applyLine(matchId, cycle, data.path("seq").asLong(), data.path("line").asText());
                    socket.publishLocal(matchId, data);
                }
                default -> socket.publishLocal(matchId, data);
            }
        } catch (Exception e) {
            log.warn("Could not apply a message from Redis: {}", e.getMessage());
        }
    }

    private void ball(String matchId, long cycle, Ball ball) {
        long last = store.lastSeq(matchId);
        if (store.cycle(matchId) == cycle && ball.seq() == last + 1) {
            store.applyRemote(ball);
            socket.publishLocal(matchId, ball);
        } else if (store.cycle(matchId) != cycle || ball.seq() > last) {
            // Redis does not keep messages, so one was missed: read the gap from the database.
            store.reload();
            if (store.cycle(matchId) == cycle) store.since(matchId, last).forEach(b -> socket.publishLocal(matchId, b));
        }
    }
}
