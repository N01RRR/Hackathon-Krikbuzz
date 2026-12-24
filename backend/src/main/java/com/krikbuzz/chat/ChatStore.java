package com.krikbuzz.chat;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** The last 100 messages of each match, in memory, so a fan who joins late sees the recent chat. */
@Component
public class ChatStore {
    private static final int KEEP = 100;
    private final Map<String, Deque<ChatMessage>> rooms = new HashMap<>();

    public synchronized void add(ChatMessage m) {
        Deque<ChatMessage> room = rooms.computeIfAbsent(m.matchId(), k -> new ArrayDeque<>());
        room.addLast(m);
        if (room.size() > KEEP) room.removeFirst();
    }

    public synchronized void clear(String matchId) {
        rooms.remove(matchId);
    }

    public synchronized List<ChatMessage> recent(String matchId) {
        return List.copyOf(rooms.getOrDefault(matchId, new ArrayDeque<>()));
    }
}
