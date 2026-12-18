package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.service.BusinessApiClient;
import com.unitbv.myquiz.thy.service.SessionService;
import com.unitbv.myquiz.thy.util.MultipartFileResource;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;

@Controller
@RequestMapping("/admin/data")
public class ThyDataManagementController {
    private static final Logger log = LoggerFactory.getLogger(ThyDataManagementController.class);

    private final SessionService sessionService;
    private final BusinessApiClient businessApiClient;
    private final ApiErrorTranslator errorTranslator;

    @Value("${MYQUIZ_API_BASE_URL}")
    private String apiBaseUrl;

    @Autowired
    public ThyDataManagementController(SessionService sessionService, BusinessApiClient businessApiClient,
                                       ApiErrorTranslator errorTranslator) {
        this.sessionService = sessionService;
        this.businessApiClient = businessApiClient;
        this.errorTranslator = errorTranslator;
    }

    @GetMapping({"", "/"})
    public String dashboard(Model model) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }
        model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());
        return ControllerSettings.VIEW_DATA_MANAGEMENT;
    }

    @GetMapping("/export-sql")
    public void exportSql(HttpServletResponse response) throws IOException {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            response.sendRedirect(ControllerSettings.PATH_AUTH_LOGIN);
            return;
        }

        HttpEntity<Void> request = sessionService.createAuthorizedRequest();
        try {
            ResponseEntity<byte[]> apiResponse = businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_DATA_EXPORT_SQL, HttpMethod.GET, request, byte[].class);
            writeSqlExportResponse(response, apiResponse);
        } catch (RestClientException e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_EXPORT_FAILED);
            log.atError().setCause(e).log("SQL export failed with code={} traceId={}", error.code(), error.traceId());
            if (handleAuthenticationFailure(error)) {
                response.sendRedirect(ControllerSettings.PATH_AUTH_LOGIN);
                return;
            }
            response.sendError(error.code().defaultStatus(), error.message());
        } catch (RuntimeException e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_EXPORT_FAILED);
            log.atError().setCause(e).log("SQL export failed");
            if (handleAuthenticationFailure(error)) {
                response.sendRedirect(ControllerSettings.PATH_AUTH_LOGIN);
                return;
            }
            response.sendError(error.code().defaultStatus(), error.message());
        }
    }

    /**
     * Writes SQL export API response to the servlet output stream.
     */
    private void writeSqlExportResponse(HttpServletResponse response, ResponseEntity<byte[]> apiResponse) throws IOException {
        response.setContentType(ControllerSettings.CONTENT_TYPE_SQL_UTF8);
        String disposition = apiResponse.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION);
        String defaultDisposition = ControllerSettings.HEADER_ATTACHMENT_FILENAME_PREFIX + ControllerSettings.FILE_MYQUIZ_BACKUP_SQL;
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, disposition != null ? disposition : defaultDisposition);

        byte[] body = apiResponse.getBody();
        if (body != null) {
            StreamUtils.copy(body, response.getOutputStream());
        }
    }

    @PostMapping("/import-sql")
    public String importSql(@RequestParam(ControllerSettings.FIELD_FILE) MultipartFile file, RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }

        if (file == null || file.isEmpty()) {
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR, ControllerSettings.MSG_SQL_FILE_REQUIRED);
            return ControllerSettings.VIEW_REDIRECT_ADMIN_DATA;
        }

        try {
            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("file", new MultipartFileResource(file));

            HttpEntity<MultiValueMap<String, Object>> request = sessionService.createMultipartRequest(body);
            ResponseEntity<String> apiResponse = businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_DATA_IMPORT_SQL, HttpMethod.POST, request, String.class);

            redirectAttributes.addFlashAttribute(
                    ControllerSettings.ATTR_MESSAGE,
                    apiResponse.getBody() != null ? apiResponse.getBody() : ControllerSettings.MSG_SQL_BACKUP_IMPORTED_SUCCESS
            );
        } catch (IOException e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.DEFAULT_INTERNAL_ERROR);
            log.atError().setCause(e).log("SQL import preparation failed with code={}", error.code());
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR, error.message());
        } catch (RestClientException e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_INVALID_SQL_BACKUP_FILE);
            log.atError().setCause(e).log("SQL import failed with code={} traceId={}", error.code(), error.traceId());
            if (handleAuthenticationFailure(error)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR, error.message());
        } catch (RuntimeException e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.DEFAULT_INTERNAL_ERROR);
            log.atError().setCause(e).log("SQL import failed");
            if (handleAuthenticationFailure(error)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR, error.message());
        }

        return ControllerSettings.VIEW_REDIRECT_ADMIN_DATA;
    }

    @GetMapping("/deleteall")
    public String deleteAllDataGet(RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR, ControllerSettings.MSG_DELETE_ALL_POST_ONLY);
        return ControllerSettings.VIEW_REDIRECT_ADMIN_DATA;
    }

    @PostMapping("/deleteall")
    public String deleteAllData(RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }

        try {
            HttpEntity<Void> request = sessionService.createAuthorizedRequest();
            businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_DATA_DELETE_ALL, HttpMethod.DELETE, request, Void.class);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_DATA_DELETED_SUCCESS);
        } catch (RestClientException e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_DELETE_ALL_FAILED_PREFIX.trim());
            log.atError().setCause(e).log("Delete-all failed with code={} traceId={}", error.code(), error.traceId());
            if (handleAuthenticationFailure(error)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR, error.message());
        } catch (RuntimeException e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.DEFAULT_INTERNAL_ERROR);
            log.atError().setCause(e).log("Delete-all failed");
            if (handleAuthenticationFailure(error)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR, error.message());
        }

        return ControllerSettings.VIEW_REDIRECT_ADMIN_DATA;
    }

    private boolean handleAuthenticationFailure(ApiErrorTranslator.UiError error) {
        if (error.code() != com.unitbv.myquiz.error.contract.ApiErrorCode.AUTHENTICATION_REQUIRED) {
            return false;
        }
        sessionService.invalidateCurrentSession();
        return true;
    }
}



