package com.krikbuzz;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.krikbuzz.feed.LiveFeedService;
import com.krikbuzz.match.Ball;
import com.krikbuzz.match.BallStore;
import com.krikbuzz.match.MatchSummary;
import com.krikbuzz.prediction.PredictionService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PredictionTest {
    @Autowired MockMvc mvc;
    @Autowired BallStore store;
    @MockitoBean LiveFeedService feed;

    @BeforeEach
    void liveMatch() {
        MatchSummary m = new MatchSummary("m1", true, "1st Innings", "", "T20", 20, "",
                new MatchSummary.Team(1, "AA", "Team A"), new MatchSummary.Team(2, "BB", "Team B"), List.of());
        when(feed.match("m1")).thenReturn(Optional.of(m));
    }

    private String fanToken(String email) throws Exception {
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"password1\",\"name\":\"Fan\"}")).andExpect(status().isCreated());
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password1\"}"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private ResultActions predict(String token, String json) throws Exception {
        return mvc.perform(post("/api/matches/m1/predictions").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private void bowl(int innings, int over, int ballInOver, int runs) {
        store.addIfNew("t|" + innings + "|" + over + "|" + ballInOver,
                new Ball("ball", 0, "m1", innings, 1L, over, ballInOver, (over - 1) + "." + ballInOver, runs, runs,
                        true, false, false, false, runs + " runs", "Bat", "Bowl", "line"));
    }

    @Test
    void twoFansCanPredictTheSameOver() throws Exception {
        String json = "{\"innings\":1,\"over\":9,\"bucket\":\"6-10\"}";
        predict(fanToken("two-a@test.com"), json).andExpect(status().isCreated());
        predict(fanToken("two-b@test.com"), json).andExpect(status().isCreated());
    }

    @Test
    void acceptsOnePredictionPerOverAndRejectsBadInput() throws Exception {
        String token = fanToken("p1@test.com");
        predict(token, "{\"innings\":1,\"over\":5,\"bucket\":\"6-10\"}").andExpect(status().isCreated());
        predict(token, "{\"innings\":1,\"over\":5,\"bucket\":\"0-5\"}").andExpect(status().isConflict());
        predict(token, "{\"innings\":1,\"over\":6,\"bucket\":\"20+\"}").andExpect(status().isBadRequest());
        predict(token, "{\"innings\":1,\"over\":99,\"bucket\":\"0-5\"}").andExpect(status().isBadRequest());
        mvc.perform(post("/api/matches/m1/predictions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"innings\":1,\"over\":7,\"bucket\":\"0-5\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    void overLocksWhenItsFirstBallIsBowled() throws Exception {
        String token = fanToken("p2@test.com");
        bowl(1, 1, 1, 1);
        predict(token, "{\"innings\":1,\"over\":1,\"bucket\":\"0-5\"}").andExpect(status().isConflict());
        predict(token, "{\"innings\":1,\"over\":2,\"bucket\":\"0-5\"}").andExpect(status().isCreated());
    }

    @Test
    void finishedOverIsScoredAndLeaderboardUpdates() throws Exception {
        String token = fanToken("p3@test.com");
        predict(token, "{\"innings\":1,\"over\":3,\"bucket\":\"6-10\"}").andExpect(status().isCreated());
        for (int b = 1; b <= 6; b++) bowl(1, 3, b, b == 1 ? 3 : 1); // 3+1+1+1+1+1 = 8 runs, so bucket 6-10
        await().atMost(5, SECONDS).untilAsserted(() -> mvc.perform(get("/api/matches/m1/leaderboard"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.leaderboard[?(@.points > 0)].points").value(10)));
    }

    @Test
    void scoringRules() {
        assertEquals(10, PredictionService.points("6-10", "6-10"));
        assertEquals(3, PredictionService.points("0-5", "6-10"));
        assertEquals(3, PredictionService.points("11+", "6-10"));
        assertEquals(0, PredictionService.points("0-5", "11+"));
        assertEquals("6-10", PredictionService.bucketOf(8));
        assertEquals("11+", PredictionService.bucketOf(11));
        assertEquals("6-10", PredictionService.normalize("6–10"));
    }
}
