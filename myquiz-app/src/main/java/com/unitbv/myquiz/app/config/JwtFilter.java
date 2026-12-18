package com.unitbv.myquiz.app.config;

import com.unitbv.myquiz.api.settings.ControllerSettings;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
public class JwtFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(JwtFilter.class);
    private final JwtUtil jwtUtil;

    @Autowired
    public JwtFilter(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return true;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        final String authHeader = request.getHeader(ControllerSettings.HEADER_AUTHORIZATION);
        String username = null;
        String jwt = null;

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            jwt = authHeader.substring(7);
            log.debug("[JwtFilter] Extracted JWT");
            try {
                username = jwtUtil.extractUsername(jwt);
            } catch (Exception e) {
                log.debug("Ignoring invalid JWT while extracting its subject ({})", e.getClass().getSimpleName());
            }
        } else {
            log.debug("[JwtFilter] No valid Bearer token found in Authorization header.");
        }

        if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                if (jwtUtil.validateToken(jwt)) {
                    // Extract roles and permissions from JWT
                    Set<String> roles = jwtUtil.extractRoles(jwt);
                    Set<String> permissions = jwtUtil.extractPermissions(jwt);

                    // Create authorities from permissions
                    List<GrantedAuthority> authorities = permissions.stream()
                            .map(SimpleGrantedAuthority::new)
                            .collect(Collectors.toList());

                    log.debug("Accepted JWT with {} roles and {} permissions", roles.size(), permissions.size());

                    // Create authentication token with permissions as authorities
                    UsernamePasswordAuthenticationToken token =
                            new UsernamePasswordAuthenticationToken(
                                username,
                                null,
                                authorities
                            );

                    // Store roles and permissions in authentication details for later access
                    Map<String, Object> details = new HashMap<>();
                    details.put("roles", roles);
                    details.put("permissions", permissions);
                    details.put("webAuthenticationDetails", new WebAuthenticationDetailsSource().buildDetails(request));
                    token.setDetails(details);

                    SecurityContextHolder.getContext().setAuthentication(token);
                    log.info("[JwtFilter] Authentication set for user {} with {} authorities",
                              username, authorities.size());
                } else {
                    log.debug("Rejected JWT because signature or expiry validation failed");
                }
            } catch (Exception e) {
                log.debug("Ignoring JWT after validation error ({})", e.getClass().getSimpleName());
            }
        } else if (username == null) {
            log.debug("JWT subject could not be extracted");
        }

        chain.doFilter(request, response);
    }
}
