package com.krikbuzz;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.krikbuzz.history.HistoryRepository;
import com.krikbuzz.match.Ball;
import com.krikbuzz.match.MatchSummary;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

// Its own database, so matches saved by other tests cannot change the paging results
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:history;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HistoryTest {
    @Autowired MockMvc mvc;
    @Autowired HistoryRepository repo;

    private MatchSummary match(String id, String home, String away, String startsAt) {
        return new MatchSummary(id, false, "Finished", home + " won by 5 runs", "T20", 20, startsAt,
                new MatchSummary.Team(1, "HH", home), new MatchSummary.Team(2, "AA", away),
                List.of(new MatchSummary.Score(1, 1, 150, 5, 20.0), new MatchSummary.Score(2, 1, 145, 8, 20.0)));
    }

    private Ball ball(long seq) {
        return new Ball("ball", seq, "h1", 1, 1L, 1, 1, "0.1", 4, 4, true, false, true, false, "FOUR", "Bat", "Bowl", "Bowl to Bat, four.");
    }

    @BeforeEach
    void seed() {
        if (!repo.exists("h1")) repo.save(match("h1", "Harbour Hawks", "Coastal Comets", "2026-12-01T10:00:00Z"), List.of(ball(1), ball(2)));
        if (!repo.exists("h2")) repo.save(match("h2", "Delhi Stars", "Mumbai Kings", "2026-12-02T10:00:00Z"), List.of());
    }

    @Test
    void anyoneCanListCompletedMatchesNewestFirst() throws Exception {
        mvc.perform(get("/api/history/matches?limit=1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.matches[0].id").value("h2"))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.matches[0].scores[0].runs").value(150));
    }

    @Test
    void searchFindsTeamsAndPagingWorks() throws Exception {
        mvc.perform(get("/api/history/matches?query=harbour")).andExpect(status().isOk())
                .andExpect(jsonPath("$.matches.length()").value(1)).andExpect(jsonPath("$.matches[0].id").value("h1"));
        mvc.perform(get("/api/history/matches?limit=1&offset=1")).andExpect(jsonPath("$.matches[0].id").value("h1"))
                .andExpect(jsonPath("$.hasMore").value(false));
    }

    @Test
    void savedMatchAndItsBallsCanBeOpened() throws Exception {
        mvc.perform(get("/api/history/matches/h1")).andExpect(status().isOk()).andExpect(jsonPath("$.note").value("Harbour Hawks won by 5 runs"));
        mvc.perform(get("/api/history/matches/h1/balls")).andExpect(status().isOk())
                .andExpect(jsonPath("$.balls.length()").value(2)).andExpect(jsonPath("$.balls[0].batter").value("Bat"));
        mvc.perform(get("/api/history/matches/nope")).andExpect(status().isNotFound());
    }

    @Test
    void archiveStatusIsAdminOnly() throws Exception {
        mvc.perform(get("/api/feed/history")).andExpect(status().isUnauthorized());
    }
}
