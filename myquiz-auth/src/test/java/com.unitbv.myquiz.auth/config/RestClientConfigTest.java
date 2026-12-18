package com.unitbv.myquiz.auth.config;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RestClientConfigTest {
    @Test
    void propagatesTraceIdToIamRequests() {
        RestTemplate restTemplate = new RestClientConfig().restTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo("http://iam.test/users"))
                .andExpect(header("X-Request-Id", "trace-2026-09-16"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        MDC.put("traceId", "trace-2026-09-16");
        try {
            assertEquals(200, restTemplate.getForEntity("http://iam.test/users", String.class).getStatusCode().value());
        } finally {
            MDC.remove("traceId");
        }
        server.verify();
    }
}
