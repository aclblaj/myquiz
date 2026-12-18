package com.unitbv.myquiz.thy.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AdminApiClientTest {

    @Test
    void sendsAuthorizedRequestToAdminEndpointDerivedFromAuthApi() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        AdminApiClient client = new AdminApiClient(restTemplate,
                new AdminApiUrlProvider("https://auth.example.test/context/api/auth"));
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("test-token");
        server.expect(requestTo("https://auth.example.test/context/api/admin/users"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer test-token"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertEquals("[]", client.exchange("/users", HttpMethod.GET,
                new HttpEntity<>(headers), String.class).getBody());
        server.verify();
    }

    @Test
    void rejectsQueryStringsInAdminPath() {
        AdminApiClient client = new AdminApiClient(new RestTemplate(),
                new AdminApiUrlProvider("https://auth.example.test/api/auth"));

        assertThrows(IllegalArgumentException.class,
                () -> client.exchange("/users?admin=true", HttpMethod.GET, HttpEntity.EMPTY, String.class));
    }

    @Test
    void encodesAdminQueryParametersSeparatelyFromPath() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        AdminApiClient client = new AdminApiClient(restTemplate,
                new AdminApiUrlProvider("https://auth.example.test/api/auth"));
        server.expect(requestTo("https://auth.example.test/api/admin/users/42/enabled?enabled=true"))
                .andExpect(method(HttpMethod.PUT))
                .andRespond(withSuccess());

        client.exchange("/users/42/enabled", Map.of("enabled", true), HttpMethod.PUT,
                HttpEntity.EMPTY, Void.class);
        server.verify();
    }
}
