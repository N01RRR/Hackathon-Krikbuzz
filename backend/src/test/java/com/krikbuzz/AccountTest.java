package com.krikbuzz;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

@SpringBootTest(properties = {"ai.primary.api-key=", "ai.backup.api-key="})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountTest {
    private static final String SIGNUP = "{\"email\":\"gone@test.com\",\"password\":\"password1\",\"name\":\"Gia\"}";

    @Autowired MockMvc mvc;

    private ResultActions send(String path, String json) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String bearer(ResultActions r) throws Exception {
        return "Bearer " + JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.token");
    }

    private int uid(String auth) throws Exception {
        return JsonPath.read(mvc.perform(get("/api/profile").header("Authorization", auth))
                .andReturn().getResponse().getContentAsString(), "$.uid");
    }

    @Test
    void deletedEmailGetsItsUidBackAndBlockedUsersAreShutOut() throws Exception {
        String first = bearer(send("/api/auth/signup", SIGNUP));
        int uid = uid(first);
        mvc.perform(post("/api/auth/delete-account").header("Authorization", first)
                .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"nope\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/delete-account").header("Authorization", first)
                .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"password1\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").header("Authorization", first)).andExpect(status().isUnauthorized());

        String second = bearer(send("/api/auth/signup", SIGNUP));
        org.junit.jupiter.api.Assertions.assertEquals(uid, uid(second));

        String admin = bearer(send("/api/auth/login",
                "{\"email\":\"admin@test.local\",\"password\":\"AdminPass123!\"}"));
        mvc.perform(get("/api/admin/users").header("Authorization", second)).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/users/" + uid + "/blocked").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"blocked\":true}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").header("Authorization", second)).andExpect(status().isUnauthorized());
        send("/api/auth/login", "{\"email\":\"gone@test.com\",\"password\":\"password1\"}")
                .andExpect(status().isForbidden());
    }
}
