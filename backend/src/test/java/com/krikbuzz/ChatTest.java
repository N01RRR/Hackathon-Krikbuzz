package com.krikbuzz;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** No AI keys in tests, so moderation here is the word list. */
@SpringBootTest(properties = {"ai.primary.api-key=", "ai.backup.api-key="})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ChatTest {
    @Autowired MockMvc mvc;

    private ResultActions send(String user, String text) throws Exception {
        return mvc.perform(post("/chat").with(jwt().jwt(j -> j.subject(user).claim("name", "Fan")))
                .contentType("application/json").content("{\"text\":\"" + text + "\"}"));
    }

    @Test
    void sendsBlocksAndLimits() throws Exception {
        send("u1", "What a shot").andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Fan"));
        send("u1", "you idiot").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("ABUSIVE"));
        for (int i = 0; i < 3; i++) send("u1", "go " + i).andExpect(status().isCreated());
        send("u1", "one more").andExpect(status().isTooManyRequests());
        send("u2", "hello").andExpect(status().isCreated());
    }

    @Test
    void needsLogin() throws Exception {
        mvc.perform(post("/chat").contentType("application/json").content("{\"text\":\"hi\"}")).andExpect(status().isUnauthorized());
    }
}
