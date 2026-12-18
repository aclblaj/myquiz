package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.service.AuthApiClient;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttributes;
import org.springframework.web.bind.support.SessionStatus;
import org.springframework.web.client.RestClientException;

import java.util.HashMap;
import java.util.Map;

/**
 * Thymeleaf controller for authentication operations.
 * Handles login, registration, and logout functionality.
 */
@Controller
@SessionAttributes(ControllerSettings.ATTR_LOGGED_IN_USER)
@RequestMapping("/auth")
public class ThyAuthController {

    private static final Logger logger = LoggerFactory.getLogger(ThyAuthController.class);

    private final AuthApiClient authApiClient;
    private final ApiErrorTranslator errorTranslator;

    @Autowired
    public ThyAuthController(AuthApiClient authApiClient, ApiErrorTranslator errorTranslator) {
        this.authApiClient = authApiClient;
        this.errorTranslator = errorTranslator;
    }

    @GetMapping("/login")
    public String loginForm(Model model) {
        logger.info("Rendering login form");
        model.addAttribute(ControllerSettings.ATTR_LOGIN_ERROR, false);
        return ControllerSettings.VIEW_LOGIN;
    }

    @PostMapping("/login")
    public String login(@RequestParam(ControllerSettings.FIELD_USERNAME) String username, @RequestParam(ControllerSettings.FIELD_PASSWORD) String password, Model model,
                        HttpServletRequest request, HttpSession session) {
        logger.info("Login attempt");
        model.addAttribute(ControllerSettings.ATTR_USERNAME, username);
        Map<String, String> req = new HashMap<>();
        req.put("identifier", username);
        req.put("password", password);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, String>> entity = new HttpEntity<>(req, headers);
        try {
            @SuppressWarnings("unchecked") ResponseEntity<Map<String, Object>> response = authApiClient.post("/login", entity, (Class<Map<String, Object>>) (Class<?>) Map.class);
            Map<String, Object> body = response.getBody();
            boolean success = false;
            String jwtToken = null;
            if (body != null && body.get("token") instanceof String token && !token.isEmpty()) {
                success = true;
                jwtToken = token;
            }
            if (response.getStatusCode() == HttpStatus.OK && success) {
                // Rotate the session identifier before attaching authenticated state.
                request.changeSessionId();
                model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, username);
                session.setAttribute(ControllerSettings.ATTR_JWT_TOKEN, jwtToken);
                logger.debug("Login succeeded and authenticated state was stored in the session");
                return ControllerSettings.REDIRECT_HOME;
            } else if (response.getStatusCode() == HttpStatus.FORBIDDEN) {
                logger.warn("Login failed: user account is not activated");
                model.addAttribute(ControllerSettings.ATTR_LOGIN_ERROR, true);
                model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, "Your account is pending activation by an administrator. Please contact support.");
                model.addAttribute(ControllerSettings.ATTR_USERNAME, username);
                return ControllerSettings.VIEW_LOGIN;
            } else if (response.getStatusCode() == HttpStatus.NOT_FOUND || response.getStatusCode() == HttpStatus.UNAUTHORIZED) {
                logger.warn("Login failed: invalid credentials or user not found");
                model.addAttribute(ControllerSettings.ATTR_LOGIN_ERROR, true);
                model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, "Invalid username or password.");
                model.addAttribute(ControllerSettings.ATTR_USERNAME, username);
                return ControllerSettings.VIEW_LOGIN;
            } else {
                logger.warn("Login failed: JWT token not received from backend");
                model.addAttribute(ControllerSettings.ATTR_LOGIN_ERROR, true);
                model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, "Login failed. Please try again or contact support.");
                model.addAttribute(ControllerSettings.ATTR_USERNAME, username);
                return ControllerSettings.VIEW_LOGIN;
            }
        } catch (RestClientException e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, "Login failed. Please try again.");
            logger.error("Login failed with API code={} traceId={}", error.code(), error.traceId(), e);
            model.addAttribute(ControllerSettings.ATTR_LOGIN_ERROR, true);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, loginMessage(error));
            model.addAttribute(ControllerSettings.ATTR_USERNAME, username);
            return ControllerSettings.VIEW_LOGIN;
        } catch (RuntimeException e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, "Login failed. Please try again.");
            logger.error("Unexpected login failure with API code={}", error.code(), e);
            model.addAttribute(ControllerSettings.ATTR_LOGIN_ERROR, true);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            model.addAttribute(ControllerSettings.ATTR_USERNAME, username);
            return ControllerSettings.VIEW_LOGIN;
        }
    }

    @GetMapping("/register")
    public String registerForm(@RequestParam(required = false) String username, Model model) {
        logger.info("Rendering register form for username: {}", username);
        model.addAttribute(ControllerSettings.ATTR_REGISTER_ERROR, false);
        if (username != null) {
            model.addAttribute(ControllerSettings.ATTR_USERNAME, username);
        }
        return ControllerSettings.VIEW_REGISTER;
    }

    @PostMapping("/register")
    public String register(@RequestParam(ControllerSettings.FIELD_USERNAME) String username, @RequestParam(ControllerSettings.ATTR_EMAIL) String email, @RequestParam(ControllerSettings.FIELD_PASSWORD) String password, Model model, HttpSession session) {
        logger.info("Registration attempt");
        model.addAttribute(ControllerSettings.ATTR_USERNAME, username);
        model.addAttribute(ControllerSettings.ATTR_EMAIL, email);
        Map<String, String> req = new HashMap<>();
        req.put(ControllerSettings.ATTR_USERNAME, username);
        req.put("email", email);
        req.put("password", password);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, String>> entity = new HttpEntity<>(req, headers);
        try {
            @SuppressWarnings("unchecked") ResponseEntity<Map<String, Object>> response = authApiClient.post(
                    "/register", entity, (Class<Map<String, Object>>) (Class<?>) Map.class);
            Map<String, Object> body = response.getBody();

            if (response.getStatusCode() == HttpStatus.CREATED && body != null) {
                // Registration successful - user created but inactive
                String message = body.get("message") != null ? body.get("message").toString() : "Registration successful. Your account is pending activation by an administrator.";
                model.addAttribute(ControllerSettings.ATTR_REGISTER_ERROR, false);
                model.addAttribute(ControllerSettings.ATTR_REGISTRATION_SUCCESS, true);
                model.addAttribute(ControllerSettings.ATTR_REGISTRATION_MESSAGE, message);
                return ControllerSettings.VIEW_REGISTER;
            } else {
                String errorMsg = errorTranslator.fromStatus(response.getStatusCode(),
                        ControllerSettings.DEFAULT_REGISTRATION_ERROR).message();
                model.addAttribute(ControllerSettings.ATTR_REGISTER_ERROR, true);
                model.addAttribute(ControllerSettings.ATTR_REGISTER_ERROR_MSG, errorMsg);
                return ControllerSettings.VIEW_REGISTER;
            }
        } catch (RestClientException e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.DEFAULT_REGISTRATION_ERROR);
            logger.error("Registration failed with API code={} traceId={}", error.code(), error.traceId(), e);
            model.addAttribute(ControllerSettings.ATTR_REGISTER_ERROR, true);
            model.addAttribute(ControllerSettings.ATTR_REGISTER_ERROR_MSG, error.message());
            return ControllerSettings.VIEW_REGISTER;
        } catch (RuntimeException e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.DEFAULT_INTERNAL_ERROR);
            logger.error("Unexpected registration failure with API code={}", error.code(), e);
            model.addAttribute(ControllerSettings.ATTR_REGISTER_ERROR, true);
            model.addAttribute(ControllerSettings.ATTR_REGISTER_ERROR_MSG, error.message());
            return ControllerSettings.VIEW_REGISTER;
        }
    }

    private String loginMessage(ApiErrorTranslator.UiError error) {
        return switch (error.code()) {
            case ACCESS_DENIED -> "Your account is pending activation by an administrator. Please contact support.";
            case AUTHENTICATION_REQUIRED, RESOURCE_NOT_FOUND -> "Invalid username or password.";
            default -> error.message();
        };
    }

    @PostMapping("/logout")
    public String logout(SessionStatus status, HttpSession session) {
        logger.info("User logged out");
        status.setComplete();
        session.invalidate();
        return ControllerSettings.REDIRECT_HOME;
    }
}
