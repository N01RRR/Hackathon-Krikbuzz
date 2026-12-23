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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthFlowTest {
    @Autowired MockMvc mvc;

    private ResultActions send(String url, String json) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private String loginToken(String email, String password) throws Exception {
        String body = send("/api/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    @Test
    void signupLoginMeAndFanCannotSeeAdminPages() throws Exception {
        send("/api/auth/signup", "{\"email\":\"fan@test.com\",\"password\":\"password1\",\"name\":\"Fan\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.token").isNotEmpty());
        send("/api/auth/signup", "{\"email\":\"fan@test.com\",\"password\":\"password1\",\"name\":\"Fan\"}")
                .andExpect(status().isConflict());

        String token = loginToken("fan@test.com", "password1");
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("fan"));
        mvc.perform(get("/api/feed/status").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        send("/api/auth/signup", "{\"email\":\"wp@test.com\",\"password\":\"password1\",\"name\":\"Wp\"}")
                .andExpect(status().isCreated());
        send("/api/auth/login", "{\"email\":\"wp@test.com\",\"password\":\"nope-nope\"}")
                .andExpect(status().isUnauthorized());
    }

    @Test
    void weakPasswordIsRejected() throws Exception {
        send("/api/auth/signup", "{\"email\":\"weak@test.com\",\"password\":\"123\",\"name\":\"Weak\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void anonymousCannotReachProtectedPages() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/feed/status")).andExpect(status().isUnauthorized());
    }

    @Test
    void seededAdminCanSeeFeedStatus() throws Exception {
        String token = loginToken("admin@test.local", "AdminPass123!");
        mvc.perform(get("/api/feed/status").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
    }
}
