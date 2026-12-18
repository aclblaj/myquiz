package com.unitbv.myquiz.thy.config;

import com.unitbv.myquiz.thy.MyQuizThymeleafApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = MyQuizThymeleafApplication.class, properties = {
        "AUTH_API_URL=http://localhost:8081/api/auth",
        "MYQUIZ_API_BASE_URL=http://localhost:8082/api",
        "jwt.secret=local-test-secret-that-is-long-enough-for-hmac-sha"
})
@AutoConfigureMockMvc
class WebSecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void loginFormRendersCsrfToken() throws Exception {
        mockMvc.perform(get("/auth/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"_csrf\"")));
    }

    @Test
    void unsafeRequestWithoutCsrfTokenIsRejected() throws Exception {
        mockMvc.perform(post("/auth/login")
                        .param("username", "alice")
                        .param("password", "secret"))
                .andExpect(status().isForbidden());
    }

    @Test
    void destructiveBrowserRoutesDoNotAcceptGet() throws Exception {
        mockMvc.perform(get("/authors/delete/1")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(get("/courses/1/delete")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(get("/question-banks/1/delete")).andExpect(status().isMethodNotAllowed());
    }
}
