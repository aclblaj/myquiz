package com.unitbv.myquiz.auth.controller;

import com.unitbv.myquiz.auth.config.JwtUtil;
import com.unitbv.myquiz.auth.dto.AuthRequest;
import com.unitbv.myquiz.auth.dto.AuthResponse;
import com.unitbv.myquiz.auth.dto.RegisterRequest;
import com.unitbv.myquiz.auth.dto.RegisterResponse;
import com.unitbv.myquiz.auth.dto.UserDTO;
import com.unitbv.myquiz.auth.dto.UserDetailsDTO;
import com.unitbv.myquiz.auth.dto.CredentialVerificationRequest;
import com.unitbv.myquiz.auth.dto.CredentialVerificationResponse;
import com.unitbv.myquiz.auth.exception.DependencyUnavailableException;
import com.unitbv.myquiz.auth.exception.ApiException;
import com.unitbv.myquiz.auth.exception.RemoteErrorMapper;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("api/auth")
@CrossOrigin(origins = "${FRONTEND_URL}")
public class AuthController {
    private static final Logger logger = LoggerFactory.getLogger(AuthController.class);
    private final RestTemplate restTemplate;
    private final JwtUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;
    private final String apiIamUrl;

    public AuthController(RestTemplate restTemplate,
                         JwtUtil jwtUtil,
                         PasswordEncoder passwordEncoder,
                         @Value("${myquiz.iam.url}") String apiIamUrl) {
        this.restTemplate = restTemplate;
        this.jwtUtil = jwtUtil;
        this.passwordEncoder = passwordEncoder;
        this.apiIamUrl = apiIamUrl;
    }

    @GetMapping("health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> response = new HashMap<>();
        response.put("status", "UP");
        response.put("service", "myquiz-auth");
        return ResponseEntity.ok(response);
    }

    @GetMapping("username-available")
    public ResponseEntity<Boolean> checkUsername(@RequestParam("username") String username) {
        logger.debug("Checking username availability");
        try {
            ResponseEntity<Boolean> response = restTemplate.getForEntity(
                    apiIamUrl + "/users/is-available/" + username,
                    Boolean.class
            );
            logger.debug("Username availability check completed");
            return ResponseEntity.status(HttpStatus.OK).body(response.getBody());
        } catch (RestClientException ex) {
            logger.error("IAM username availability request failed");
            throw new DependencyUnavailableException("IAM username availability request failed", ex);
        }
    }

    @PostMapping("register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        logger.info("Registration attempt received");
        if (userExistsInIam(request.getUsername()) || userExistsInIam(request.getEmail())) {
            logger.warn("Registration rejected because the account already exists");
            throw new ApiException(ApiErrorCode.CONFLICT, "Username or email is already registered");
        }

        RegisterRequest registerRequest = new RegisterRequest();
        registerRequest.setUsername(request.getUsername());
        registerRequest.setEmail(request.getEmail());
        registerRequest.setPassword(passwordEncoder.encode(request.getPassword()));
        try {
            logger.info("Sending registration request to IAM");
            ResponseEntity<RegisterResponse> creationResponse = restTemplate.postForEntity(
                    apiIamUrl + "/users/create", registerRequest, RegisterResponse.class);
            logger.info("IAM response: status={}", creationResponse.getStatusCode());
            if (creationResponse.getStatusCode() != HttpStatus.CREATED || creationResponse.getBody() == null
                    || creationResponse.getBody().getUser() == null) {
                throw new ApiException(ApiErrorCode.INTERNAL_ERROR, "IAM registration returned an invalid response");
            }

            UserDTO createdUser = creationResponse.getBody().getUser();
            Long userId = createdUser.getId();
            assignGuestRole(userId);

            logger.info("Registration completed; account awaits administrator activation");
            AuthResponse response = new AuthResponse(null);
            response.setMessage("Registration successful. Your account is pending activation by an administrator.");
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (HttpStatusCodeException e) {
            throw mapRemoteFailure("IAM registration", e);
        } catch (RestClientException e) {
            throw new DependencyUnavailableException("IAM registration request failed", e);
        }
    }

    @PostMapping("login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody AuthRequest request) {
        try {
            CredentialVerificationRequest verificationRequest = new CredentialVerificationRequest(
                    request.getIdentifier(), request.getPassword());
            ResponseEntity<CredentialVerificationResponse> response = restTemplate.postForEntity(
                    apiIamUrl + "/internal/users/verify-credentials",
                    verificationRequest,
                    CredentialVerificationResponse.class);

            CredentialVerificationResponse verification = response.getBody();
            if (verification == null || !verification.isValid()
                    || verification.getId() == null || verification.getUsername() == null) {
                throw new ApiException(ApiErrorCode.AUTHENTICATION_REQUIRED, "Invalid credentials");
            }

            Set<String> roles = fetchUserRoles(verification.getId());
            Set<String> permissions = fetchUserPermissions(verification.getId());
            String token = jwtUtil.generateToken(verification.getUsername(), roles, permissions);
            return ResponseEntity.ok(new AuthResponse(token));
        } catch (HttpStatusCodeException e) {
            throw mapRemoteFailure("IAM credential verification", e);
        } catch (RestClientException e) {
            throw new DependencyUnavailableException("IAM credential verification failed", e);
        }
    }

    /**
     * Check if a user has a specific permission
     * @param username The username to check
     * @param permission The permission name to check
     * @return true if user has the permission, false otherwise
     */
    @GetMapping("check-permission")
    public ResponseEntity<Boolean> checkPermission(
            @RequestParam("username") String username,
            @RequestParam("permission") String permission) {
        logger.debug("Checking user permission");
        try {
            // Get user details to fetch user ID
            String userUrl = apiIamUrl + "/users/find/" + username;
            ResponseEntity<UserDetailsDTO> userResponse = restTemplate.getForEntity(userUrl, UserDetailsDTO.class);

            if (userResponse.getStatusCode() != HttpStatus.OK || userResponse.getBody() == null) {
                logger.debug("Permission check did not find a matching account");
                return ResponseEntity.ok(false);
            }

            Long userId = userResponse.getBody().getId();

            // Fetch user permissions
            Set<String> permissions = fetchUserPermissions(userId);

            boolean hasPermission = permissions.contains(permission);
            logger.debug("User permission check completed");

            return ResponseEntity.ok(hasPermission);
        } catch (HttpClientErrorException.NotFound e) {
            logger.debug("Permission check did not find a matching account");
            return ResponseEntity.ok(false);
        } catch (RestClientException e) {
            logger.error("IAM permission request failed", e);
            throw new DependencyUnavailableException("IAM permission request failed", e);
        }
    }

    /**
     * Get IAM statistics (users, roles, permissions counts) from myquiz-iam
     * @return Map containing entity counts
     */
    @GetMapping("iam-statistics")
    public ResponseEntity<Map<String, Long>> getIamStatistics() {
        logger.info("Fetching IAM statistics");
        Map<String, Long> stats = new HashMap<>();

        try {
            // Get users count
            String usersUrl = apiIamUrl + "/users";
            ResponseEntity<Object[]> usersResponse = restTemplate.getForEntity(usersUrl, Object[].class);
            if (usersResponse.getStatusCode() != HttpStatus.OK || usersResponse.getBody() == null) {
                throw new DependencyUnavailableException("IAM users statistics response was incomplete", null);
            }
            stats.put("users", (long) usersResponse.getBody().length);

            // Get roles count
            String rolesUrl = apiIamUrl + "/roles";
            ResponseEntity<Object[]> rolesResponse = restTemplate.getForEntity(rolesUrl, Object[].class);
            if (rolesResponse.getStatusCode() != HttpStatus.OK || rolesResponse.getBody() == null) {
                throw new DependencyUnavailableException("IAM roles statistics response was incomplete", null);
            }
            stats.put("roles", (long) rolesResponse.getBody().length);

            // Get permissions count
            String permissionsUrl = apiIamUrl + "/permissions";
            ResponseEntity<Object[]> permissionsResponse = restTemplate.getForEntity(permissionsUrl, Object[].class);
            if (permissionsResponse.getStatusCode() != HttpStatus.OK || permissionsResponse.getBody() == null) {
                throw new DependencyUnavailableException("IAM permissions statistics response was incomplete", null);
            }
            stats.put("permissions", (long) permissionsResponse.getBody().length);

            logger.info("IAM statistics retrieved successfully: {} entities", stats.size());
            return ResponseEntity.ok(stats);
        } catch (RestClientException e) {
            logger.error("Error fetching IAM statistics: {}", e.getMessage());
            throw RemoteErrorMapper.map("IAM statistics lookup", e);
        }
    }

    /**
     * Assign GUEST role to new user
     */
    private void assignGuestRole(Long userId) {
        try {
            // First, get GUEST role ID
            String rolesUrl = apiIamUrl + "/roles";
            ResponseEntity<Object[]> rolesResponse = restTemplate.getForEntity(rolesUrl, Object[].class);
            if (rolesResponse.getStatusCode() == HttpStatus.OK && rolesResponse.getBody() != null) {
                for (Object roleObj : rolesResponse.getBody()) {
                    if (roleObj instanceof java.util.LinkedHashMap) {
                        @SuppressWarnings("unchecked")
                        java.util.Map<String, Object> roleMap = (java.util.Map<String, Object>) roleObj;
                        if ("GUEST".equals(roleMap.get("name"))) {
                            Object roleIdObj = roleMap.get("id");
                            Long guestRoleId = null;
                            if (roleIdObj instanceof Integer) {
                                guestRoleId = ((Integer) roleIdObj).longValue();
                            } else if (roleIdObj instanceof Long) {
                                guestRoleId = (Long) roleIdObj;
                            }

                            if (guestRoleId != null) {
                                // Assign GUEST role to user
                                String assignUrl = apiIamUrl + "/users/" + userId + "/roles/" + guestRoleId;
                                restTemplate.postForEntity(assignUrl, null, Object.class);
                                logger.info("Assigned GUEST role to user {}", userId);
                            }
                            break;
                        }
                    }
                }
            }
        } catch (RestClientException e) {
            logger.error("Failed to assign the default role in IAM", e);
            throw new DependencyUnavailableException("IAM guest-role assignment failed", e);
        }
    }

    /**
     * Fetch user roles from IAM service
     */
    private Set<String> fetchUserRoles(Long userId) {
        try {
            String url = apiIamUrl + "/users/" + userId + "/roles";
            ResponseEntity<Object[]> response = restTemplate.getForEntity(url, Object[].class);
            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                Set<String> roleNames = new HashSet<>();
                for (Object roleObj : response.getBody()) {
                    if (roleObj instanceof java.util.LinkedHashMap) {
                        @SuppressWarnings("unchecked")
                        java.util.Map<String, Object> roleMap = (java.util.Map<String, Object>) roleObj;
                        if (roleMap.get("name") != null) {
                            roleNames.add(roleMap.get("name").toString());
                        }
                    }
                }
                return roleNames;
            }
        } catch (RestClientException e) {
            logger.error("IAM role lookup failed", e);
            throw new DependencyUnavailableException("IAM role lookup failed", e);
        }
        throw new DependencyUnavailableException("IAM role lookup returned no usable response", null);
    }

    /**
     * Fetch user permissions from IAM service (merged from all roles)
     */
    private Set<String> fetchUserPermissions(Long userId) {
        try {
            String url = apiIamUrl + "/users/" + userId + "/permissions";
            ResponseEntity<Object[]> response = restTemplate.getForEntity(url, Object[].class);
            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                Set<String> permissionNames = new HashSet<>();
                for (Object permObj : response.getBody()) {
                    if (permObj instanceof java.util.LinkedHashMap) {
                        @SuppressWarnings("unchecked")
                        java.util.Map<String, Object> permMap = (java.util.Map<String, Object>) permObj;
                        if (permMap.get("name") != null) {
                            permissionNames.add(permMap.get("name").toString());
                        }
                    }
                }
                return permissionNames;
            }
        } catch (RestClientException e) {
            logger.error("IAM permission lookup failed", e);
            throw new DependencyUnavailableException("IAM permission lookup failed", e);
        }
        throw new DependencyUnavailableException("IAM permission lookup returned no usable response", null);
    }

    private boolean userExistsInIam(String identifier) {
        try {
            ResponseEntity<UserDetailsDTO> response = restTemplate.getForEntity(
                    apiIamUrl + "/users/find/" + identifier, UserDetailsDTO.class);
            return response.getStatusCode() == HttpStatus.OK && response.getBody() != null;
        } catch (HttpClientErrorException.NotFound exception) {
            return false;
        } catch (HttpStatusCodeException exception) {
            throw mapRemoteFailure("IAM user existence check", exception);
        } catch (RestClientException exception) {
            throw new DependencyUnavailableException("IAM user existence check failed", exception);
        }
    }

    private ApiException mapRemoteFailure(String operation, HttpStatusCodeException exception) {
        return RemoteErrorMapper.map(operation, exception);
    }
}
