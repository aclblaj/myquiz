package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.app.exception.GlobalApiExceptionHandler;
import com.unitbv.myquiz.app.exception.ProblemDetailFactory;
import com.unitbv.myquiz.app.exception.PublicErrorCatalog;
import com.unitbv.myquiz.app.exception.RequestCorrelationFilter;
import com.unitbv.myquiz.app.exception.ApiException;
import com.unitbv.myquiz.app.services.admin.DataCleanupService;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Locale;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class DataCleanupErrorHandlingHttpTest {

    private MockMvc mockMvc;

    @Mock
    private DataCleanupService dataCleanupService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("error.access-denied.title", Locale.ENGLISH, "Access denied");
        messages.addMessage("error.access-denied.detail", Locale.ENGLISH, "You do not have permission to perform this operation.");
        messages.addMessage("error.internal-error.title", Locale.ENGLISH, "Internal server error");
        messages.addMessage("error.internal-error.detail", Locale.ENGLISH, "The server could not complete the request.");

        GlobalApiExceptionHandler advice = new GlobalApiExceptionHandler(
                new ProblemDetailFactory(new PublicErrorCatalog(messages)));
        DataCleanupController controller = new DataCleanupController(dataCleanupService);

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .addPlaceholderValue("FRONTEND_URL", "http://localhost")
                .setControllerAdvice(advice)
                .addFilters(new RequestCorrelationFilter())
                .build();
    }

    @Test
    void deleteAllWithoutPermissionUsesCentralAccessDeniedProblemDetail() throws Exception {
        mockMvc.perform(delete("/api/data/deleteall")
                        .header(RequestCorrelationFilter.HEADER_NAME, "cleanup-forbidden-1"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.ACCESS_DENIED.name()))
                .andExpect(jsonPath("$.traceId").value("cleanup-forbidden-1"));
    }

    @Test
    void statisticsUnexpectedFailureUsesCentralInternalProblemDetail() throws Exception {
        when(dataCleanupService.getDataStatistics()).thenThrow(new IllegalStateException("database details"));

        mockMvc.perform(get("/api/data/statistics")
                        .header(RequestCorrelationFilter.HEADER_NAME, "cleanup-statistics-1"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.INTERNAL_ERROR.name()))
                .andExpect(jsonPath("$.traceId").value("cleanup-statistics-1"));
    }

    @Test
    void activeDuplicateDeletionReturnsConflictProblemDetail() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                "tester", "n/a", java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("CLEAN_DATABASE"))));
        org.mockito.Mockito.doThrow(new ApiException(ApiErrorCode.CONFLICT, "Active jobs"))
                .when(dataCleanupService).deleteAllDataExceptUsersRolesPermissions();

        mockMvc.perform(delete("/api/data/deleteall")
                        .header(RequestCorrelationFilter.HEADER_NAME, "cleanup-active-jobs-1"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.CONFLICT.name()))
                .andExpect(jsonPath("$.traceId").value("cleanup-active-jobs-1"));
    }

    @Test
    void sqlExport_successKeepsBinaryDownloadContract() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                "tester", "n/a", java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("BACKUP_DATABASE"))));
        when(dataCleanupService.exportNonAuthDataAsSql()).thenReturn("CREATE TABLE sample;\n");

        mockMvc.perform(get("/api/data/export-sql")
                        .header(RequestCorrelationFilter.HEADER_NAME, "cleanup-export-1"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_OCTET_STREAM))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment; filename=myQuestionBanks_backup_")))
                .andExpect(content().bytes("CREATE TABLE sample;\n".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
}
