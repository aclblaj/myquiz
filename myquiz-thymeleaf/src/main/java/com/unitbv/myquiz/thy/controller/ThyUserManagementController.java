package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.api.util.PaginationParams;
import com.unitbv.myquiz.api.util.PaginationResult;
import com.unitbv.myquiz.api.util.PaginationSupport;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.pagination.PaginationView;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Thymeleaf controller for user management in admin interface
 */
@Controller
@RequestMapping(ControllerSettings.PATH_ADMIN_USERS)
public class ThyUserManagementController {

    private static final Logger logger = LoggerFactory.getLogger(ThyUserManagementController.class);

    private final AdminApiClient adminApiClient;
    private final SessionService sessionService;
    private final ApiErrorTranslator errorTranslator;

    @Autowired
    public ThyUserManagementController(AdminApiClient adminApiClient, SessionService sessionService,
                                       ApiErrorTranslator errorTranslator) {
        this.adminApiClient = adminApiClient;
        this.sessionService = sessionService;
        this.errorTranslator = errorTranslator;
    }

    private String buildAdminUserUrl(Long userId) {
        return ControllerSettings.API_ADMIN_USERS + "/" + userId;
    }

    /**
     * Validates session and permission required for user management actions.
     */
    private String requireManageUsersPermission() {
        String sessionCheck = sessionService.validateSessionOrRedirect();
        if (sessionCheck != null) return sessionCheck;
        if (!sessionService.hasAdminRole()) {
            logger.warn("Access denied: missing ADMIN role");
            return ControllerSettings.REDIRECT_ACCESS_DENIED;
        }
        if (!sessionService.hasPermission(ControllerSettings.PERMISSION_MODIFY_USER)) {
            logger.warn("Access denied: missing permission {}", ControllerSettings.PERMISSION_MODIFY_USER);
            return ControllerSettings.REDIRECT_ACCESS_DENIED;
        }
        return null;
    }

    private String buildUsersRedirectWithError(String errorMessage) {
        if (errorMessage == null) return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
        return UriComponentsBuilder.fromPath(ControllerSettings.PATH_ADMIN_USERS)
                .queryParam(ControllerSettings.ATTR_ERROR, errorMessage)
                .build()
                .toUriString()
                .replaceFirst("^", "redirect:");
    }

    private String buildUserEditRedirect(Long userId, String errorMessage) {
        if (errorMessage == null) return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
        UriComponentsBuilder builder = UriComponentsBuilder
                .fromPath(ControllerSettings.PATH_ADMIN_USERS + "/" + userId + "/edit");
        if (errorMessage != null && !errorMessage.isBlank()) {
            builder.queryParam(ControllerSettings.ATTR_ERROR, errorMessage);
        }
        return "redirect:" + builder.build().toUriString();
    }

    /**
     * List all users
     */
    @GetMapping({"", "/"})
    public String listUsers(@RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                            @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
                            Model model) {
        String denied = requireManageUsersPermission();
        if (denied != null) return denied;
        logger.info("Fetching user list");
        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        try {
            HttpEntity<Void> request = sessionService.createAuthorizedRequest();
            ResponseEntity<List<Map<String, Object>>> response = adminApiClient.exchange(
                ControllerSettings.API_ADMIN_USERS,
                HttpMethod.GET,
                request,
                new ParameterizedTypeReference<>() {}
            );

            List<Map<String, Object>> users = response.getBody() != null ? response.getBody() : List.of();
            PaginationResult<Map<String, Object>> result = PaginationSupport.paginate(users, pagination);
            model.addAttribute(ControllerSettings.ATTR_USERS, result.items());
            model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, result.page());
            model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, result.pageSize());
            model.addAttribute(ControllerSettings.ATTR_TOTAL_PAGES, result.totalPages());
            model.addAttribute(ControllerSettings.ATTR_TOTAL_ELEMENTS, result.totalElements());
            model.addAttribute(ControllerSettings.ATTR_PAGINATION, PaginationView.of(
                    ControllerSettings.PATH_ADMIN_USERS, result.page(), result.pageSize(), result.totalPages(),
                    result.totalElements(), Map.of()));
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());
            return ControllerSettings.VIEW_ADMIN_USER_LIST;
        } catch (Exception e) {
            String errorMessage = safeErrorMessage(e, ControllerSettings.MSG_FAILED_LOAD_USERS);
            if (errorMessage == null) return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            model.addAttribute(ControllerSettings.ATTR_ERROR, errorMessage);
            model.addAttribute(ControllerSettings.ATTR_USERS, List.of());
            model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, pagination.page());
            model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, pagination.pageSize());
            model.addAttribute(ControllerSettings.ATTR_TOTAL_PAGES, 0);
            model.addAttribute(ControllerSettings.ATTR_TOTAL_ELEMENTS, 0L);
            model.addAttribute(ControllerSettings.ATTR_PAGINATION, PaginationView.of(
                    ControllerSettings.PATH_ADMIN_USERS, pagination.page(), pagination.pageSize(), 0, 0, Map.of()));
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());
            return ControllerSettings.VIEW_ADMIN_USER_LIST;
        }
    }

    /**
     * Show user edit form
     */
    @GetMapping("/{id}/edit")
    public String editUserForm(@PathVariable(ControllerSettings.PATH_ID) Long id, Model model) {
        String denied = requireManageUsersPermission();
        if (denied != null) return denied;
        logger.info("Loading edit form for user {}", id);
        try {
            HttpEntity<Void> request = sessionService.createAuthorizedRequest();

            // Fetch user details
            ResponseEntity<Map<String, Object>> userResponse = adminApiClient.exchange(
                buildAdminUserUrl(id),
                HttpMethod.GET,
                request,
                new ParameterizedTypeReference<>() {}
            );

            // Fetch all roles
            ResponseEntity<List<Map<String, Object>>> rolesResponse = adminApiClient.exchange(
                ControllerSettings.API_ADMIN_ROLES,
                HttpMethod.GET,
                request,
                new ParameterizedTypeReference<>() {}
            );

            Map<String, Object> user = userResponse.getBody();
            List<Map<String, Object>> allRoles = rolesResponse.getBody();

            // Get user's current role names
            @SuppressWarnings("unchecked")
            Set<String> userRoles = user != null && user.get("roleNames") != null
                ? new HashSet<>((Collection<String>) user.get("roleNames"))
                : new HashSet<>();

            model.addAttribute(ControllerSettings.ATTR_USER, user);
            model.addAttribute(ControllerSettings.ATTR_ALL_ROLES, allRoles != null ? allRoles : List.of());
            model.addAttribute(ControllerSettings.ATTR_USER_ROLES, userRoles);
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());

            return ControllerSettings.VIEW_ADMIN_USER_EDIT;
        } catch (Exception e) {
            return buildUsersRedirectWithError(safeErrorMessage(e, ControllerSettings.MSG_FAILED_LOAD_USER));
        }
    }

    /**
     * Update user enabled status
     */
    @PostMapping("/{id}/enabled")
    public String updateUserEnabled(@PathVariable(ControllerSettings.PATH_ID) Long id, @RequestParam(ControllerSettings.PARAM_ENABLED) Boolean enabled) {
        String denied = requireManageUsersPermission();
        if (denied != null) return denied;
        logger.info("Updating user {} enabled status to {}", id, enabled);
        try {
            HttpEntity<Void> request = sessionService.createAuthorizedRequest();
            adminApiClient.exchange(buildAdminUserUrl(id) + ControllerSettings.API_ADMIN_ENABLED_SUFFIX,
                    Map.of("enabled", enabled), HttpMethod.PUT, request, Void.class);
            return ControllerSettings.REDIRECT_ADMIN_USERS;
        } catch (Exception e) {
            return buildUsersRedirectWithError(safeErrorMessage(e, ControllerSettings.MSG_FAILED_UPDATE_USER));
        }
    }

    /**
     * Assign role to user
     */
    @PostMapping("/{userId}/roles/assign")
    public String assignRole(@PathVariable(ControllerSettings.PATH_USER_ID) Long userId, @RequestParam(ControllerSettings.PARAM_ROLE_ID) Long roleId) {
        String denied = requireManageUsersPermission();
        if (denied != null) return denied;
        logger.info("Assigning role {} to user {}", roleId, userId);
        try {
            HttpEntity<Void> request = sessionService.createAuthorizedRequest();
            adminApiClient.exchange(
                buildAdminUserUrl(userId) + "/roles/" + roleId,
                HttpMethod.POST,
                request,
                Void.class
            );
            return buildUserEditRedirect(userId, null);
        } catch (Exception e) {
            return buildUserEditRedirect(userId, safeErrorMessage(e, ControllerSettings.MSG_FAILED_ASSIGN_ROLE));
        }
    }

    /**
     * Remove role from user
     */
    @PostMapping("/{userId}/roles/{roleId}/remove")
    public String removeRole(@PathVariable(ControllerSettings.PATH_USER_ID) Long userId, @PathVariable(ControllerSettings.PATH_ROLE_ID) Long roleId) {
        String denied = requireManageUsersPermission();
        if (denied != null) return denied;
        logger.info("Removing role {} from user {}", roleId, userId);
        try {
            HttpEntity<Void> request = sessionService.createAuthorizedRequest();
            adminApiClient.exchange(
                buildAdminUserUrl(userId) + "/roles/" + roleId,
                HttpMethod.DELETE,
                request,
                Void.class
            );
            return buildUserEditRedirect(userId, null);
        } catch (Exception e) {
            return buildUserEditRedirect(userId, safeErrorMessage(e, ControllerSettings.MSG_FAILED_REMOVE_ROLE));
        }
    }

    /**
     * Delete user
     */
    @PostMapping("/{id}/delete")
    public String deleteUser(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        String denied = requireManageUsersPermission();
        if (denied != null) return denied;
        logger.info("Deleting user {}", id);
        try {
            HttpEntity<Void> request = sessionService.createAuthorizedRequest();
            adminApiClient.exchange(
                buildAdminUserUrl(id),
                HttpMethod.DELETE,
                request,
                Void.class
            );
            return ControllerSettings.REDIRECT_ADMIN_USERS;
        } catch (Exception e) {
            return buildUsersRedirectWithError(safeErrorMessage(e, ControllerSettings.MSG_FAILED_DELETE_USER));
        }
    }

    private String safeErrorMessage(Throwable failure, String fallbackMessage) {
        ApiErrorTranslator.UiError error = errorTranslator.translate(failure, fallbackMessage);
        logger.error("User management request failed; code={}", error.code(), failure);
        if (error.code() == com.unitbv.myquiz.error.contract.ApiErrorCode.AUTHENTICATION_REQUIRED) {
            sessionService.invalidateCurrentSession();
            return null;
        }
        return error.message();
    }
}

