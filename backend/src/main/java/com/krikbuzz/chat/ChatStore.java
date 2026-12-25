package com.krikbuzz.chat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Chat is saved in the database. The last 100 messages of each match are also held in memory for late joiners. */
@Component
public class ChatStore {
    private static final int KEEP = 100;
    private final Map<String, Deque<ChatMessage>> rooms = new HashMap<>();
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

    public ChatStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        long since = System.currentTimeMillis() - 3L * 24 * 60 * 60 * 1000;
        jdbc.query("select data_json from chat_messages where sent_at > ? order by sent_at", rs -> {
            try {
                remember(mapper.readValue(rs.getString(1), ChatMessage.class));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Unreadable chat message in the database", e);
            }
        }, since);
    }

    public void add(ChatMessage m) {
        try {
            jdbc.update("insert into chat_messages (id, match_id, sent_at, data_json) values (?, ?, ?, ?)",
                    m.id(), m.matchId(), m.at(), mapper.writeValueAsString(m));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        remember(m);
    }

    /** Keeps a message in memory only, for one another instance has already saved. */
    public synchronized void remember(ChatMessage m) {
        Deque<ChatMessage> room = rooms.computeIfAbsent(m.matchId(), k -> new ArrayDeque<>());
        room.addLast(m);
        if (room.size() > KEEP) room.removeFirst();
    }

    public void clear(String matchId) {
        jdbc.update("delete from chat_messages where match_id = ?", matchId);
        forget(matchId);
    }

    public synchronized void forget(String matchId) {
        rooms.remove(matchId);
    }

    public synchronized List<ChatMessage> recent(String matchId) {
        return List.copyOf(rooms.getOrDefault(matchId, new ArrayDeque<>()));
    }
}
