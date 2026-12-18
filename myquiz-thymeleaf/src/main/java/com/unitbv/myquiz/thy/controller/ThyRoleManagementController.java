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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttributes;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Thymeleaf controller for role management in admin interface
 */
@Controller
@SessionAttributes(ControllerSettings.ATTR_LOGGED_IN_USER)
@RequestMapping("/admin/roles")
public class ThyRoleManagementController {

    private static final Logger logger = LoggerFactory.getLogger(ThyRoleManagementController.class);
    private static final String PERMISSION_MANAGE_ROLES = "MODIFY_ROLE";
    private static final String REDIRECT_NO_PERMISSION = "redirect:/?error=Access+denied";
    private final AdminApiClient adminApiClient;
    private final SessionService sessionService;
    private final ApiErrorTranslator errorTranslator;

    @Autowired
    public ThyRoleManagementController(AdminApiClient adminApiClient, SessionService sessionService,
                                       ApiErrorTranslator errorTranslator) {
        this.adminApiClient = adminApiClient;
        this.sessionService = sessionService;
        this.errorTranslator = errorTranslator;
    }

    private String requirePermission(String permission) {
        String sessionCheck = sessionService.validateSessionOrRedirect();
        if (sessionCheck != null) return sessionCheck;
        if (!sessionService.hasAdminRole()) {
            logger.warn("Access denied: missing ADMIN role");
            return REDIRECT_NO_PERMISSION;
        }
        if (!sessionService.hasPermission(permission)) {
            logger.warn("Access denied: missing permission {}", permission);
            return REDIRECT_NO_PERMISSION;
        }
        return null;
    }

    /**
     * List all roles
     */
    @GetMapping({"", "/"})
    public String listRoles(Model model) {
        String denied = requirePermission(PERMISSION_MANAGE_ROLES);
        if (denied != null) return denied;
        logger.info("Fetching role list");
        try {
            HttpEntity<Void> request = sessionService.createAuthorizedRequest();
            ResponseEntity<List<Map<String, Object>>> response = adminApiClient.exchange(
                    "/roles", HttpMethod.GET, request,
                    new ParameterizedTypeReference<List<Map<String, Object>>>() {
                    }
            );

            model.addAttribute(ControllerSettings.ATTR_ROLES, response.getBody());
            return "admin/role-list";
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = translateError(e, "Failed to load roles");
            if (error.code() == com.unitbv.myquiz.error.contract.ApiErrorCode.AUTHENTICATION_REQUIRED) {
                sessionService.invalidateCurrentSession();
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            model.addAttribute(ControllerSettings.ATTR_ERROR, error.message());
            return "admin/role-list";
        }
    }

    /**
     * Show role add form
     */
    @GetMapping("/new")
    public String newRoleForm(Model model) {
        String denied = requirePermission(PERMISSION_MANAGE_ROLES);
        if (denied != null) return denied;
        logger.info("Loading new role form");
        model.addAttribute(ControllerSettings.ATTR_ROLE, new HashMap<String, String>());
        return "admin/role-add";
    }

    /**
     * Create new role
     */
    @PostMapping("/new")
    public String createRole(@RequestParam(ControllerSettings.FIELD_NAME) String name, @RequestParam(ControllerSettings.PARAM_DESCRIPTION) String description, RedirectAttributes flash) {
        String denied = requirePermission(PERMISSION_MANAGE_ROLES);
        if (denied != null) return denied;
        logger.info("Creating new role: {}", name);
        try {
            Map<String, String> roleData = new HashMap<>();
            roleData.put("name", name);
            roleData.put("description", description);

            HttpEntity<Map<String, String>> request = sessionService.createAuthorizedRequest(roleData);
            adminApiClient.exchange("/roles", HttpMethod.POST, request, Map.class);
            return "redirect:/admin/roles";
        } catch (Exception e) {
            flash.addFlashAttribute("submittedRoleName", name);
            flash.addFlashAttribute("submittedRoleDescription", description);
            return redirectWithError("redirect:/admin/roles/new", e, "Failed to create role");
        }
    }

    /**
     * Show role edit form
     */
    @GetMapping("/{id}/edit")
    public String editRoleForm(@PathVariable(ControllerSettings.PATH_ID) Long id, Model model) {
        String denied = requirePermission(PERMISSION_MANAGE_ROLES);
        if (denied != null) return denied;
        logger.info("Loading edit form for role {}", id);
        try {
            HttpEntity<Void> request = sessionService.createAuthorizedRequest();

            // Fetch role details
            ResponseEntity<Map<String, Object>> roleResponse = adminApiClient.exchange(
                    "/roles/" + id, HttpMethod.GET, request, new ParameterizedTypeReference<Map<String, Object>>() {
                    }
            );

            // Fetch all permissions
            ResponseEntity<List<Map<String, Object>>> permissionsResponse = adminApiClient.exchange(
                    "/permissions", HttpMethod.GET, request,
                    new ParameterizedTypeReference<List<Map<String, Object>>>() {
                    }
            );

            Map<String, Object> role = roleResponse.getBody();
            List<Map<String, Object>> allPermissions = permissionsResponse.getBody();

            // Get role's current permission names
            @SuppressWarnings("unchecked") Set<String> rolePermissions = role != null && role.get("permissionNames") != null ? new HashSet<>(
                    (Collection<String>) role.get("permissionNames")) : new HashSet<>();

            model.addAttribute(ControllerSettings.ATTR_ROLE, role);
            model.addAttribute(ControllerSettings.ATTR_ALL_PERMISSIONS, allPermissions);
            model.addAttribute(ControllerSettings.ATTR_ROLE_PERMISSIONS, rolePermissions);

            return "admin/role-edit";
        } catch (Exception e) {
            return redirectWithError("redirect:/admin/roles", e, "Failed to load role");
        }
    }

    /**
     * Update role
     */
    @PostMapping("/{id}/update")
    public String updateRole(@PathVariable(ControllerSettings.PATH_ID) Long id, @RequestParam(ControllerSettings.FIELD_NAME) String name, @RequestParam(ControllerSettings.PARAM_DESCRIPTION) String description, RedirectAttributes flash) {
        String denied = requirePermission(PERMISSION_MANAGE_ROLES);
        if (denied != null) return denied;
        logger.info("Updating role {}", id);
        try {
            Map<String, String> roleData = new HashMap<>();
            roleData.put("name", name);
            roleData.put("description", description);

            HttpEntity<Map<String, String>> request = sessionService.createAuthorizedRequest(roleData);
            adminApiClient.exchange("/roles/" + id, HttpMethod.PUT, request, Void.class);
            return "redirect:/admin/roles";
        } catch (Exception e) {
            flash.addFlashAttribute("submittedRoleName", name);
            flash.addFlashAttribute("submittedRoleDescription", description);
            return redirectWithError("redirect:/admin/roles/" + id + "/edit", e, "Failed to update role");
        }
    }

    /**
     * Assign permission to role
     */
    @PostMapping("/{roleId}/permissions/assign")
    public String assignPermission(@PathVariable(ControllerSettings.PATH_ROLE_ID) Long roleId, @RequestParam(ControllerSettings.PARAM_PERMISSION_ID) Long permissionId) {
        String denied = requirePermission(PERMISSION_MANAGE_ROLES);
        if (denied != null) return denied;
        logger.info("Assigning permission {} to role {}", permissionId, roleId);
        try {
            HttpEntity<Void> request = sessionService.createAuthorizedRequest();
            adminApiClient.exchange("/roles/" + roleId + "/permissions/" + permissionId, HttpMethod.POST, request, Void.class);
            return "redirect:/admin/roles/" + roleId + "/edit";
        } catch (Exception e) {
            return redirectWithError("redirect:/admin/roles/" + roleId + "/edit", e, "Failed to assign permission");
        }
    }

    /**
     * Remove permission from role
     */
    @PostMapping("/{roleId}/permissions/{permissionId}/remove")
    public String removePermission(@PathVariable(ControllerSettings.PATH_ROLE_ID) Long roleId, @PathVariable(ControllerSettings.PATH_PERMISSION_ID) Long permissionId) {
        String denied = requirePermission(PERMISSION_MANAGE_ROLES);
        if (denied != null) return denied;
        logger.info("Removing permission {} from role {}", permissionId, roleId);
        try {
            HttpEntity<Void> request = sessionService.createAuthorizedRequest();
            adminApiClient.exchange("/roles/" + roleId + "/permissions/" + permissionId, HttpMethod.DELETE, request, Void.class);
            return "redirect:/admin/roles/" + roleId + "/edit";
        } catch (Exception e) {
            return redirectWithError("redirect:/admin/roles/" + roleId + "/edit", e, "Failed to remove permission");
        }
    }

    /**
     * Delete role
     */
    @PostMapping("/{id}/delete")
    public String deleteRole(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        String denied = requirePermission(PERMISSION_MANAGE_ROLES);
        if (denied != null) return denied;
        logger.info("Deleting role {}", id);
        try {
            HttpEntity<Void> request = sessionService.createAuthorizedRequest();
            adminApiClient.exchange("/roles/" + id, HttpMethod.DELETE, request, Void.class);
            return "redirect:/admin/roles";
        } catch (Exception e) {
            return redirectWithError("redirect:/admin/roles", e, "Failed to delete role");
        }
    }

    private ApiErrorTranslator.UiError translateError(Throwable failure, String fallbackMessage) {
        ApiErrorTranslator.UiError error = errorTranslator.translate(failure, fallbackMessage);
        logger.error("Role management request failed; code={}", error.code(), failure);
        return error;
    }

    private String redirectWithError(String redirect, Throwable failure, String fallbackMessage) {
        ApiErrorTranslator.UiError error = translateError(failure, fallbackMessage);
        if (error.code() == com.unitbv.myquiz.error.contract.ApiErrorCode.AUTHENTICATION_REQUIRED) {
            sessionService.invalidateCurrentSession();
            return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
        }
        return UriComponentsBuilder.fromUriString(redirect)
                .queryParam(ControllerSettings.ATTR_ERROR, error.message())
                .build()
                .encode()
                .toUriString();
    }
}

