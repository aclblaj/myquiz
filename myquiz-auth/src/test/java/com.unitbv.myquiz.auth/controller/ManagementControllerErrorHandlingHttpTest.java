package com.unitbv.myquiz.auth.controller;

import com.unitbv.myquiz.auth.exception.GlobalApiExceptionHandler;
import com.unitbv.myquiz.auth.exception.ProblemDetailFactory;
import com.unitbv.myquiz.auth.exception.PublicErrorCatalog;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class ManagementControllerErrorHandlingHttpTest {
    @Test
    void userManagementReturnsProblemDetailForIamOutage() throws Exception {
        RestTemplate restTemplate = unavailableFor("http://iam/users");
        MockMvc mockMvc = standaloneSetup(new UserManagementController(restTemplate, "http://iam"))
                .setControllerAdvice(handler()).addPlaceholderValue("FRONTEND_URL", "http://frontend").build();

        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.DEPENDENCY_UNAVAILABLE.name()));
    }

    @Test
    void roleManagementReturnsProblemDetailForIamOutage() throws Exception {
        RestTemplate restTemplate = unavailableFor("http://iam/roles");
        MockMvc mockMvc = standaloneSetup(new RoleManagementController(restTemplate, "http://iam"))
                .setControllerAdvice(handler()).addPlaceholderValue("FRONTEND_URL", "http://frontend").build();

        mockMvc.perform(get("/api/admin/roles"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.DEPENDENCY_UNAVAILABLE.name()));
    }

    @Test
    void permissionManagementReturnsProblemDetailForIamOutage() throws Exception {
        RestTemplate restTemplate = unavailableFor("http://iam/permissions");
        MockMvc mockMvc = standaloneSetup(new PermissionManagementController(restTemplate, "http://iam"))
                .setControllerAdvice(handler()).addPlaceholderValue("FRONTEND_URL", "http://frontend").build();

        mockMvc.perform(get("/api/admin/permissions"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.DEPENDENCY_UNAVAILABLE.name()));
    }

    private static RestTemplate unavailableFor(String url) {
        RestTemplate restTemplate = mock(RestTemplate.class);
        when(restTemplate.getForEntity(eq(url), eq(Object[].class)))
                .thenThrow(new ResourceAccessException("connection refused"));
        return restTemplate;
    }

    private static GlobalApiExceptionHandler handler() {
        StaticMessageSource messages = new StaticMessageSource();
        for (ApiErrorCode code : ApiErrorCode.values()) {
            messages.addMessage(code.titleKey(), Locale.ENGLISH, code.name());
            messages.addMessage(code.detailKey(), Locale.ENGLISH, "Public detail for " + code.name());
        }
        return new GlobalApiExceptionHandler(new ProblemDetailFactory(new PublicErrorCatalog(messages)));
    }
}
