package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.api.interfaces.DataCleanupApi;
import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.app.exception.ApiException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.app.services.admin.DataCleanupService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * REST controller for data cleanup operations.
 * Implements comprehensive data management endpoints while preserving user data.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/data")
@CrossOrigin(origins = "${FRONTEND_URL}")
public class DataCleanupController implements DataCleanupApi {
    private static final Logger log = LoggerFactory.getLogger(DataCleanupController.class);

    private final DataCleanupService dataCleanupService;

    @Override
    public ResponseEntity<Void> deleteAllData() {
        if (!hasPermission(ControllerSettings.PERMISSION_CLEAN_DATABASE)) {
            throw new ApiException(ApiErrorCode.ACCESS_DENIED, "CLEAN_DATABASE permission required");
        }
        log.info("DELETE /api/data/deleteall - Deleting all questionBanks data");
        dataCleanupService.deleteAllDataExceptUsersRolesPermissions();
        log.info("All questionBanks data deleted successfully");
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<Map<String, Long>> getStatistics() {
        log.info("GET /api/data/statistics - Getting database statistics");
        Map<String, Long> statistics = dataCleanupService.getDataStatistics();
        log.info("Statistics retrieved successfully: {}", statistics.keySet());
        return ResponseEntity.ok(statistics);
    }

    @Override
    public ResponseEntity<byte[]> exportSqlBackup() {
        if (!hasPermission(ControllerSettings.PERMISSION_BACKUP_DATABASE)) {
            throw new ApiException(ApiErrorCode.ACCESS_DENIED, "BACKUP_DATABASE permission required");
        }

        log.info("GET /api/data/export-sql - Exporting SQL backup for non-auth data");
        String sql = dataCleanupService.exportNonAuthDataAsSql();
        String timestamp = OffsetDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String fileName = "myQuestionBanks_backup_" + timestamp + ".sql";

        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + fileName).body(sql.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public ResponseEntity<String> importSqlBackup(MultipartFile file) {
        if (!hasPermission(ControllerSettings.PERMISSION_RESTORE_DATABASE)) {
            throw new ApiException(ApiErrorCode.ACCESS_DENIED, "RESTORE_DATABASE permission required");
        }

        log.info("POST /api/data/import-sql - Importing SQL backup");
        dataCleanupService.importNonAuthDataFromSql(file);
        return ResponseEntity.ok("SQL backup imported successfully");
    }

    private boolean hasPermission(String permission) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream().anyMatch(authority -> permission.equals(authority.getAuthority()));
    }
}

