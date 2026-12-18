package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.service.AdminApiClient;
import com.unitbv.myquiz.thy.service.SessionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.SessionAttributes;

import java.util.List;
import java.util.Map;

/**
 * Thymeleaf controller for permission viewing in admin interface
 */
@Controller
@SessionAttributes(ControllerSettings.ATTR_LOGGED_IN_USER)
@RequestMapping("/admin/permissions")
public class ThyPermissionManagementController {

    private static final Logger logger = LoggerFactory.getLogger(ThyPermissionManagementController.class);

    private final AdminApiClient adminApiClient;
    private final SessionService sessionService;
    private final ApiErrorTranslator errorTranslator;

    @Autowired
    public ThyPermissionManagementController(AdminApiClient adminApiClient, SessionService sessionService,
                                             ApiErrorTranslator errorTranslator) {
        this.adminApiClient = adminApiClient;
        this.sessionService = sessionService;
        this.errorTranslator = errorTranslator;
    }

    /**
     * List all permissions
     */
    @GetMapping({"", "/"})
    public String listPermissions(Model model) {
        String sessionCheck = sessionService.validateSessionOrRedirect();
        if (sessionCheck != null) return sessionCheck;
        if (!sessionService.hasAdminRole()) {
            return "redirect:/?error=Access+denied";
        }
        if (!sessionService.hasPermission("MODIFY_ROLE") && !sessionService.hasPermission("MODIFY_USER")) {
            return "redirect:/?error=Access+denied";
        }
        logger.info("Fetching permission list");
        try {
            HttpEntity<Void> request = sessionService.createAuthorizedRequest();
            ResponseEntity<List<Map<String, Object>>> response = adminApiClient.exchange(
                    "/permissions", HttpMethod.GET, request,
                    new ParameterizedTypeReference<List<Map<String, Object>>>() {
                    }
            );

            model.addAttribute(ControllerSettings.ATTR_PERMISSIONS, response.getBody());
            return "admin/permission-list";
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, "Failed to load permissions");
            logger.error("Permission management request failed; code={}", error.code(), e);
            if (error.code() == com.unitbv.myquiz.error.contract.ApiErrorCode.AUTHENTICATION_REQUIRED) {
                sessionService.invalidateCurrentSession();
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            model.addAttribute(ControllerSettings.ATTR_ERROR, error.message());
            return "admin/permission-list";
        }
    }
}

