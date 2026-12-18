package com.unitbv.myquiz.auth.controller;

import com.unitbv.myquiz.auth.config.JwtUtil;
import com.unitbv.myquiz.auth.dto.RegisterRequest;
import com.unitbv.myquiz.auth.dto.RegisterResponse;
import com.unitbv.myquiz.auth.dto.UserDTO;
import com.unitbv.myquiz.auth.dto.UserDetailsDTO;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthRegistrationFlowTest {

    @Test
    void registrationChecksUniquenessHashesPasswordAndAssignsGuestRole() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        AuthController controller = new AuthController(restTemplate, mock(JwtUtil.class),
                passwordEncoder, "http://iam/api");
        HttpClientErrorException notFound = HttpClientErrorException.create(
                HttpStatus.NOT_FOUND, "Not Found", null, null, null);
        when(restTemplate.getForEntity(contains("/users/find/"), eq(UserDetailsDTO.class)))
                .thenThrow(notFound);

        LinkedHashMap<String, Object> guestRole = new LinkedHashMap<>();
        guestRole.put("id", 3);
        guestRole.put("name", "GUEST");
        when(restTemplate.getForEntity(contains("/roles"), eq(Object[].class)))
                .thenReturn(ResponseEntity.ok(new Object[]{guestRole}));
        when(restTemplate.postForEntity(contains("/users/create"), any(RegisterRequest.class), eq(RegisterResponse.class)))
                .thenReturn(ResponseEntity.status(HttpStatus.CREATED).body(
                        new RegisterResponse(true, "created", new UserDTO(42L, "alice", "alice@example.test"))));
        when(restTemplate.postForEntity(contains("/users/42/roles/3"), isNull(), eq(Object.class)))
                .thenReturn(ResponseEntity.ok(new Object()));

        ResponseEntity<?> response = controller.register(
                new RegisterRequest("alice", "alice@example.test", "plain-test-password"));

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertTrue(((com.unitbv.myquiz.auth.dto.AuthResponse) response.getBody()).getMessage()
                .contains("pending activation by an administrator"));

        org.mockito.ArgumentCaptor<RegisterRequest> requestCaptor =
                org.mockito.ArgumentCaptor.forClass(RegisterRequest.class);
        verify(restTemplate).postForEntity(contains("/users/create"), requestCaptor.capture(), eq(RegisterResponse.class));
        String storedPassword = requestCaptor.getValue().getPassword();
        assertNotEquals("plain-test-password", storedPassword);
        assertTrue(passwordEncoder.matches("plain-test-password", storedPassword));
        verify(restTemplate).postForEntity(contains("/users/42/roles/3"), isNull(), eq(Object.class));
    }
}
