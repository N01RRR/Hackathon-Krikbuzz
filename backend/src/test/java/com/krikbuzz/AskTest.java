package com.krikbuzz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.ask.AskService;
import com.krikbuzz.history.HistoryRepository;
import com.krikbuzz.match.Ball;
import com.krikbuzz.match.MatchSummary;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** A fake AI server stands in for the real one, including a primary that is out of free requests. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AskTest {
    static volatile String reply = "{\"topic\":\"UNKNOWN\"}";
    static final AtomicInteger backupCalls = new AtomicInteger();
    static final HttpServer server = start();

    static HttpServer start() {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            s.createContext("/primary", x -> {
                x.getRequestBody().readAllBytes();
                x.sendResponseHeaders(429, -1);
                x.close();
            });
            s.createContext("/backup", x -> {
                x.getRequestBody().readAllBytes();
                backupCalls.incrementAndGet();
                byte[] body = new ObjectMapper().writeValueAsBytes(java.util.Map.of("choices",
                        List.of(java.util.Map.of("message", java.util.Map.of("content", reply)))));
                x.getResponseHeaders().add("Content-Type", "application/json");
                x.sendResponseHeaders(200, body.length);
                x.getResponseBody().write(body);
                x.close();
            });
            s.start();
            return s;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void ai(DynamicPropertyRegistry r) {
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        r.add("ai.primary.base-url", () -> url + "/primary");
        r.add("ai.primary.api-key", () -> "k");
        r.add("ai.backup.base-url", () -> url + "/backup");
        r.add("ai.backup.api-key", () -> "k");
    }

    @Autowired AskService service;
    @Autowired HistoryRepository repo;
    @Autowired MockMvc mvc;

    private static Ball ball(int seq, int innings, long team, int runs, boolean six, boolean wicket, String batter, String bowler) {
        return new Ball("ball", seq, "a1", innings, team, 1, seq, "0." + seq, runs, runs, true, wicket, false, six,
                wicket ? "WICKET" : runs + " runs", batter, bowler, "");
    }

    @BeforeEach
    void seed() {
        if (repo.exists("a1")) return;
        repo.save(new MatchSummary("a1", false, "Finished", "Hawks won by 6 runs", "T20", 20, "2026-12-01T10:00:00Z",
                new MatchSummary.Team(1, "HH", "Hawks"), new MatchSummary.Team(2, "CC", "Comets"),
                List.of(new MatchSummary.Score(1, 1, 10, 0, 0.2), new MatchSummary.Score(2, 2, 4, 1, 0.2))),
                List.of(ball(1, 1, 1L, 6, true, false, "Ravi Sharma", "Tom Lee"),
                        ball(2, 1, 1L, 4, false, false, "Amit Sharma", "Tom Lee"),
                        ball(3, 2, 2L, 4, false, false, "Joe Root", "Ravi Sharma"),
                        ball(4, 2, 2L, 0, false, true, "Joe Root", "Ravi Sharma")));
    }

    private String ask(String question, String aiReply) {
        reply = aiReply;
        return service.ask("a1", question).orElseThrow().answer();
    }

    @Test
    void commonQuestionsNeedNoAi() {
        int before = backupCalls.get();
        assertEquals("Result: Hawks won by 6 runs", ask("Who won the match?", ""));
        assertTrue(ask("What is the score?", "").contains("Hawks: 10/0"));
        assertEquals(before, backupCalls.get());
    }

    @Test
    void backupAnswersWhenPrimaryIsRateLimited() {
        assertTrue(ask("How did Ravi Sharma bat?", "{\"topic\":\"BATTER\",\"player\":\"Ravi Sharma\"}")
                .startsWith("Ravi Sharma: 6 runs from 1 balls"));
    }

    @Test
    void refusesInsteadOfGuessing() {
        String no = AskService.NO_DATA;
        assertEquals(no, ask("Who won the toss?", "{\"topic\":\"UNKNOWN\"}"));
        assertEquals(no, ask("Tell me a joke", "Sure! Here is one"));
        // shared surname, player not in the match, and a player the fan never mentioned
        assertEquals(no, ask("How many runs for Sharma?", "{\"topic\":\"BATTER\",\"player\":\"Sharma\"}"));
        assertEquals(no, ask("How many did Kohli score?", "{\"topic\":\"BATTER\",\"player\":\"Kohli\"}"));
        assertEquals(no, ask("How many did he score?", "{\"topic\":\"BATTER\",\"player\":\"Joe Root\"}"));
        // over that was never bowled, and a number the AI ignored
        assertEquals(no, ask("What happened in over 15?", "{\"topic\":\"OVERS\",\"over\":15}"));
        assertEquals(no, ask("Top scorer after 10 overs?", "{\"topic\":\"TOP_BATTER\"}"));
        assertEquals(no, ask("How many runs are needed?", ""));
    }

    @Test
    void endpointNeedsLoginAndKnownMatch() throws Exception {
        String body = "{\"question\":\"What is the score?\"}";
        mvc.perform(post("/api/matches/a1/ask").contentType("application/json").content(body)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/matches/a1/ask").with(jwt()).contentType("application/json").content(body)).andExpect(status().isOk());
        mvc.perform(post("/api/matches/zz/ask").with(jwt()).contentType("application/json").content(body)).andExpect(status().isNotFound());
    }
}
