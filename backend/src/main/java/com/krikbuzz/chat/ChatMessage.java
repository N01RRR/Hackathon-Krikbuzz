package com.krikbuzz.chat;

/** "type" is always "chat" so WebSocket clients can tell it apart from balls. */
public record ChatMessage(String type, String id, String matchId, String name, String text, long at,
                          Long uid, Long avatar) {
}
