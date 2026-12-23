package com.krikbuzz;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.krikbuzz.auth.AppUser;
import com.krikbuzz.auth.MailService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "auth.require-email-confirmation=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VerificationTest {
    @Autowired MockMvc mvc;
    @MockitoBean MailService mail;

    private ResultActions send(String url, String json) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void codeFlowVerifiesTheAccount() throws Exception {
        when(mail.sendCode(any(), anyString())).thenReturn(true);
        send("/api/auth/signup", "{\"email\":\"otp@test.com\",\"password\":\"password1\",\"name\":\"Otp\"}")
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.needsVerification").value(true));

        // Not verified yet, so login is blocked
        send("/api/auth/login", "{\"email\":\"otp@test.com\",\"password\":\"password1\"}")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("EMAIL_NOT_CONFIRMED"));

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(mail).sendCode(any(AppUser.class), code.capture());

        send("/api/auth/verify", "{\"email\":\"otp@test.com\",\"code\":\"000000\"}").andExpect(status().isBadRequest());
        String wrong = code.getValue().equals("000001") ? "000002" : "000001";
        send("/api/auth/verify", "{\"email\":\"otp@test.com\",\"code\":\"" + wrong + "\"}").andExpect(status().isBadRequest());

        send("/api/auth/verify", "{\"email\":\"otp@test.com\",\"code\":\"" + code.getValue() + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        send("/api/auth/login", "{\"email\":\"otp@test.com\",\"password\":\"password1\"}").andExpect(status().isOk());
    }
}
