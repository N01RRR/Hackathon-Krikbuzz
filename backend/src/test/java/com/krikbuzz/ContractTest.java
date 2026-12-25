package com.krikbuzz;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Routes named in the problem statement. The demo timer is off in tests. */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:contract;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "ai.primary.api-key=", "ai.backup.api-key="})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ContractTest {
    @Autowired MockMvc mvc;

    private ResultActions send(String path, String auth, String json) throws Exception {
        var request = post(path).contentType(MediaType.APPLICATION_JSON).content(json);
        if (auth != null) request.header("Authorization", auth);
        return mvc.perform(request);
    }

    private static String bearer(ResultActions r) throws Exception {
        return "Bearer " + JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.token");
    }

    @Test
    void signupChatAndSimulate() throws Exception {
        String fan = bearer(send("/api/auth/signup", null,
                "{\"email\":\"c@test.com\",\"password\":\"password1\",\"name\":\"Cee\"}").andExpect(status().isCreated()));
        send("/api/matches/demo/chat", fan, "{\"text\":\"Great shot\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.matchId").value("demo"));

        send("/api/matches/demo/simulate", fan, "{}").andExpect(status().isForbidden());
        String admin = bearer(send("/api/auth/login", null,
                "{\"email\":\"admin@test.local\",\"password\":\"AdminPass123!\"}"));
        send("/api/matches/demo/simulate", admin, "{}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.ball.type").value("ball"));
        send("/api/matches/demo/simulate", admin, "{}").andExpect(jsonPath("$.ball.seq").value(2));
        mvc.perform(get("/api/matches")).andExpect(jsonPath("$[0].id").value("demo"));
        mvc.perform(get("/api/matches/demo/balls?since=1"))
                .andExpect(jsonPath("$.balls.length()").value(1)).andExpect(jsonPath("$.balls[0].seq").value(2));
    }
}
