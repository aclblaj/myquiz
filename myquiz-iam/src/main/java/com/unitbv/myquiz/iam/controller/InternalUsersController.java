package com.unitbv.myquiz.iam.controller;

import com.unitbv.myquiz.iam.dto.CredentialVerificationRequest;
import com.unitbv.myquiz.iam.dto.CredentialVerificationResponse;
import com.unitbv.myquiz.iam.entity.User;
import com.unitbv.myquiz.iam.service.UsersService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
@RequestMapping("api/internal/users")
public class InternalUsersController {
    private static final String DUMMY_PASSWORD_HASH = "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";
    private final UsersService usersService;
    private final PasswordEncoder passwordEncoder;

    public InternalUsersController(UsersService usersService, PasswordEncoder passwordEncoder) {
        this.usersService = usersService;
        this.passwordEncoder = passwordEncoder;
    }

    @PostMapping("/verify-credentials")
    public ResponseEntity<CredentialVerificationResponse> verifyCredentials(
            @Valid @RequestBody CredentialVerificationRequest request) {
        Optional<User> user = usersService.getByUsernameOrEmail(request.getIdentifier());
        String storedHash = user.map(User::getHashedPassword).orElse(DUMMY_PASSWORD_HASH);
        boolean passwordMatches = passwordEncoder.matches(request.getPassword(), storedHash);
        if (user.isEmpty() || !Boolean.TRUE.equals(user.get().getEnabled()) || !passwordMatches) {
            return ResponseEntity.ok(CredentialVerificationResponse.invalid());
        }

        User authenticatedUser = user.get();
        return ResponseEntity.ok(CredentialVerificationResponse.valid(
                authenticatedUser.getId(), authenticatedUser.getUsername(), authenticatedUser.getEmail()));
    }
}
