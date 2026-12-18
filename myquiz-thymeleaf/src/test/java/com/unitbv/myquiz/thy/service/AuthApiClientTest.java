package com.unitbv.myquiz.thy.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AuthApiClientTest {

    @Test
    void postsLoginPayloadToConfiguredAuthEndpoint() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        AuthApiClient client = new AuthApiClient(restTemplate, "https://auth.example.test/api/auth/");
        server.expect(requestTo("https://auth.example.test/api/auth/login"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"token\":\"sample\"}", MediaType.APPLICATION_JSON));

        assertEquals("{\"token\":\"sample\"}", client.post("/login",
                new HttpEntity<>(Map.of("identifier", "alice")), String.class).getBody());
        server.verify();
    }

    @Test
    void rejectsAbsoluteAndQueryBearingPaths() {
        AuthApiClient client = new AuthApiClient(new RestTemplate(), "https://auth.example.test/api/auth");

        assertThrows(IllegalArgumentException.class,
                () -> client.post("https://other.example.test/login", HttpEntity.EMPTY, String.class));
        assertThrows(IllegalArgumentException.class,
                () -> client.post("/login?admin=true", HttpEntity.EMPTY, String.class));
    }
}
