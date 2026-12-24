package com.krikbuzz;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {"ai.primary.api-key=", "ai.backup.api-key="})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProfileTest {
    @Autowired MockMvc mvc;

    private static String png(int side) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB), "png", out);
        return "{\"image\":\"" + Base64.getEncoder().encodeToString(out.toByteArray()) + "\"}";
    }

    @Test
    void renameAndUploadKeepTheSameUid() throws Exception {
        String body = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"prof@test.com\",\"password\":\"password1\",\"name\":\"Sam\"}"))
                .andReturn().getResponse().getContentAsString();
        String auth = "Bearer " + JsonPath.read(body, "$.token");
        int uid = JsonPath.read(mvc.perform(get("/api/profile").header("Authorization", auth))
                .andReturn().getResponse().getContentAsString(), "$.uid");

        mvc.perform(put("/api/profile").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Sam the Great\",\"uid\":1}"))
                .andExpect(jsonPath("$.username").value("Sam the Great"));
        mvc.perform(get("/api/profile").header("Authorization", auth)).andExpect(jsonPath("$.uid").value(uid));

        mvc.perform(put("/api/profile/avatar").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(png(500))).andExpect(status().isBadRequest());
        mvc.perform(put("/api/profile/avatar").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(png(64))).andExpect(status().isOk());
        mvc.perform(get("/api/users/" + uid + "/avatar")).andExpect(status().isOk());
        // The browser sends an Origin header through the dev proxy, so CORS must allow these methods
        String origin = "http://localhost:5173";
        mvc.perform(put("/api/profile").header("Origin", origin).header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"Sam Again\"}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/profile/avatar").header("Origin", origin).header("Authorization", auth))
                .andExpect(status().isOk());
        mvc.perform(get("/api/profile")).andExpect(status().isUnauthorized());
    }
}
