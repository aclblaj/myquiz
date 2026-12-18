package com.unitbv.myquiz.auth.config;

import com.unitbv.myquiz.auth.AuthServiceApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(
        classes = AuthServiceApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "jwt.secret=auth-rate-limit-test-secret-with-at-least-32-bytes",
                "iam.internal-service-key=auth-rate-limit-test-internal-key-with-32-bytes",
                "myquiz.iam.url=http://127.0.0.1:1/api",
                "FRONTEND_URL=http://localhost:8080",
                "myquiz.auth.rate-limit.login.capacity=2",
                "myquiz.auth.rate-limit.login.window-ms=60000"
        })
class LoginRateLimitHttpTest {
    @LocalServerPort
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void loginReturns429AndRetryAfterOnceAddressLimitIsReached() throws Exception {
        assertEquals(503, login().statusCode());
        assertEquals(503, login().statusCode());

        HttpResponse<String> limited = login();
        assertEquals(429, limited.statusCode());
        assertEquals("60", limited.headers().firstValue("Retry-After").orElseThrow());
        assertTrue(limited.body().contains("TOO_MANY_REQUESTS"));
    }

    private HttpResponse<String> login() throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/api/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"identifier\":\"nobody\",\"password\":\"wrong\"}"))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
