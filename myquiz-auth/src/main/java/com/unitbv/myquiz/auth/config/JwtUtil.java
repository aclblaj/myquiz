package com.unitbv.myquiz.auth.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.util.*;
import io.jsonwebtoken.Jwts;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
public class JwtUtil {
    private static final Logger log = LoggerFactory.getLogger(JwtUtil.class);
    @Value("${jwt.secret}")
    private String jwtSecret;
    @Value("${jwt.issuer}")
    private String jwtIssuer;
    @Value("${jwt.audience}")
    private String jwtAudience;
    @Value("${jwt.expiration-ms:3600000}")
    private long jwtExpirationMillis;

    @PostConstruct
    private void validateSecret() {
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must contain at least 32 UTF-8 bytes");
        }
        if (jwtExpirationMillis <= 0 || jwtIssuer.isBlank() || jwtAudience.isBlank()) {
            throw new IllegalStateException("JWT issuer, audience and expiration must be configured");
        }
    }

    private SecretKey getSecretKey() {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException("JWT secret is not configured");
        }
        return Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Generate JWT token with username, roles, and permissions
     * 
     * @param username    User's username
     * @param roles       Set of role names
     * @param permissions Set of permission names
     * @return JWT token string
     */
    public String generateToken(String username, Set<String> roles, Set<String> permissions) {
        log.debug("[JwtUtil] Generating token with {} roles and {} permissions",
                roles.size(), permissions.size());

        return Jwts.builder()
                .subject(username)
                .issuer(jwtIssuer)
                .audience().add(jwtAudience).and()
                .claim("roles", new ArrayList<>(roles))
                .claim("permissions", new ArrayList<>(permissions))
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + jwtExpirationMillis))
                .signWith(getSecretKey())
                .compact();
    }

    public String extractUsername(String token) {
        try {
            return parser()
                    .parseSignedClaims(token)
                    .getPayload()
                    .getSubject();
        } catch (Exception e) {
            log.debug("[JwtUtil] Failed to extract token subject ({})", e.getClass().getSimpleName());
            throw e;
        }
    }

    public boolean validateToken(String token) {
        try {
            Claims claims = parser()
                    .parseSignedClaims(token)
                    .getPayload();
            return claims.getSubject() != null
                    && claims.getExpiration() != null
                    && claims.getExpiration().after(new Date());
        } catch (Exception e) {
            log.debug("[JwtUtil] Token validation failed: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    /**
     * Extract roles from JWT token
     * 
     * @param token JWT token
     * @return Set of role names
     */
    public Set<String> extractRoles(String token) {
        try {
            Claims claims = parser()
                    .parseSignedClaims(token)
                    .getPayload();

            List<String> rolesList = claims.get("roles", List.class);
            if (rolesList != null) {
                return new HashSet<>(rolesList);
            }
            return new HashSet<>();
        } catch (Exception e) {
            log.error("[JwtUtil] Failed to extract roles from token: {}", e.getMessage());
            return new HashSet<>();
        }
    }

    /**
     * Extract permissions from JWT token
     * 
     * @param token JWT token
     * @return Set of permission names
     */
    public Set<String> extractPermissions(String token) {
        try {
            Claims claims = parser()
                    .parseSignedClaims(token)
                    .getPayload();

            List<String> permissionsList = claims.get("permissions", List.class);
            if (permissionsList != null) {
                return new HashSet<>(permissionsList);
            }
            return new HashSet<>();
        } catch (Exception e) {
            log.error("[JwtUtil] Failed to extract permissions from token: {}", e.getMessage());
            return new HashSet<>();
        }
    }

    private io.jsonwebtoken.JwtParser parser() {
        return Jwts.parser().verifyWith(getSecretKey())
                .requireIssuer(jwtIssuer)
                .requireAudience(jwtAudience)
                .build();
    }

}
