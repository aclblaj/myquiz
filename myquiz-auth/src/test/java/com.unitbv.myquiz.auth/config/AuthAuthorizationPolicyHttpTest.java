package com.unitbv.myquiz.auth.config;

import com.unitbv.myquiz.auth.AuthServiceApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(
        classes = AuthServiceApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "jwt.secret=auth-policy-test-secret-with-at-least-32-bytes",
                "iam.internal-service-key=auth-policy-test-internal-key-with-32-bytes",
                "myquiz.iam.url=http://127.0.0.1:1/api",
                "FRONTEND_URL=http://localhost:8080"
        })
class AuthAuthorizationPolicyHttpTest {

    @LocalServerPort
    private int port;

    @Autowired
    private JwtUtil jwtUtil;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void permissionManagementRequiresAdministratorAndModifyPermission() throws Exception {
        assertEquals(HttpStatus.UNAUTHORIZED.value(),
                get("/api/admin/permissions", null).statusCode());
        assertEquals(HttpStatus.FORBIDDEN.value(),
                get("/api/admin/permissions", token(Set.of("ADMINISTRATOR"), Set.of("MODIFY_ROLE")))
                        .statusCode());
        assertEquals(HttpStatus.FORBIDDEN.value(),
                get("/api/admin/permissions", token(Set.of("TEACHER"), Set.of("MODIFY_PERMISSION")))
                        .statusCode());
        // A 503 means authorization passed and the controller reached the deliberately unavailable IAM test URL.
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(),
                get("/api/admin/permissions", token(Set.of("ADMINISTRATOR"), Set.of("MODIFY_PERMISSION")))
                        .statusCode());
    }

    @Test
    void userAndRoleManagementRequireTheirMatchingPermissions() throws Exception {
        assertEquals(HttpStatus.UNAUTHORIZED.value(), get("/api/admin/users", null).statusCode());
        assertEquals(HttpStatus.FORBIDDEN.value(),
                get("/api/admin/users", token(Set.of("TEACHER"), Set.of("MODIFY_USER"))).statusCode());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(),
                get("/api/admin/users", token(Set.of("ADMINISTRATOR"), Set.of("MODIFY_USER"))).statusCode());

        assertEquals(HttpStatus.FORBIDDEN.value(),
                get("/api/admin/roles", token(Set.of("ADMINISTRATOR"), Set.of("MODIFY_USER"))).statusCode());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(),
                get("/api/admin/roles", token(Set.of("ADMINISTRATOR"), Set.of("MODIFY_ROLE"))).statusCode());
    }

    @Test
    void permissionLookupRequiresAdministratorAndModifyUser() throws Exception {
        assertEquals(HttpStatus.UNAUTHORIZED.value(),
                get("/api/auth/check-permission?username=admin&permission=MODIFY_USER", null).statusCode());
        assertEquals(HttpStatus.FORBIDDEN.value(),
                get("/api/auth/check-permission?username=admin&permission=MODIFY_USER",
                        token(Set.of("TEACHER"), Set.of("MODIFY_USER"))).statusCode());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(),
                get("/api/auth/check-permission?username=admin&permission=MODIFY_USER",
                        token(Set.of("ADMINISTRATOR"), Set.of("MODIFY_USER"))).statusCode());
    }

    @Test
    void iamStatisticsRequiresItsDedicatedPermission() throws Exception {
        assertEquals(HttpStatus.FORBIDDEN.value(),
                get("/api/auth/iam-statistics", token(Set.of("ADMINISTRATOR"), Set.of("MODIFY_USER")))
                        .statusCode());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(),
                get("/api/auth/iam-statistics", token(Set.of("TEACHER"), Set.of("VIEW_EXTENDED_STATISTICS")))
                        .statusCode());
    }

    private HttpResponse<String> get(String path, String jwt) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + path)).GET();
        if (jwt != null) {
            request.header("Authorization", "Bearer " + jwt);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String token(Set<String> roles, Set<String> permissions) {
        return jwtUtil.generateToken("policy-test-user", roles, permissions);
    }
}
