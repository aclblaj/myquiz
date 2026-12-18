package com.unitbv.myquiz.app.upload.api;

import com.unitbv.myquiz.api.settings.ControllerSettings;

import com.unitbv.myquiz.api.dto.ArchiveFolderUploadResultDto;
import com.unitbv.myquiz.api.dto.ArchiveUploadResultDto;
import com.unitbv.myquiz.api.interfaces.UploadApi;
import com.unitbv.myquiz.api.types.StudyYear;
import com.unitbv.myquiz.api.types.TemplateType;
import com.unitbv.myquiz.app.exception.ApiException;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.upload.application.UploadApplicationService;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.app.upload.api.support.UploadResponseFactory;
import com.unitbv.myquiz.app.upload.api.support.TemplateTypeResolver;
import com.unitbv.myquiz.app.upload.api.support.UploadRequestValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * REST Controller for file upload operations.
 * <p>
 * Handles Excel and Archive (ZIP) uploads following upload-sd.md specifications.
 * This controller focuses on HTTP request/response handling and delegates all
 * business logic to UploadApplicationService.
 * <p>
 * Endpoints:
 * - POST /api/upload/excel - Upload single Excel file
 * - POST /api/upload/archive - Upload ZIP archive with multiple Excel files
 */
@RestController
@RequestMapping("/api")
public class UploadController implements UploadApi {
    private static final Logger logger = LoggerFactory.getLogger(UploadController.class);
    private static final String MSG_FILE_EMPTY = "File is empty";
    private static final String MSG_ARCHIVE_FILE_EMPTY = "Archive file is empty";
    private static final String MSG_XML_FILE_EMPTY = "XML file is empty";
    private static final String MSG_QUESTION_BANK_REQUIRED = "QuestionBank name is required";
    private static final String LOG_EXCEL_VALIDATION_FAILED = "Excel upload failed - validation error";
    private static final String LOG_EXCEL_UNEXPECTED_FAILED = "Excel upload failed - unexpected error";
    private static final String LOG_ARCHIVE_VALIDATION_FAILED = "Archive upload failed - validation error";
    private static final String LOG_ARCHIVE_UNEXPECTED_FAILED = "Archive upload failed - unexpected error";
    private static final String LOG_XML_VALIDATION_FAILED = "XML upload failed - validation error";
    private static final String LOG_XML_UNEXPECTED_FAILED = "XML upload failed - unexpected error";
    private static final String LOG_ARCHIVE_FOLDER_VALIDATION_FAILED = "Archive folder upload failed - validation error";
    private static final String LOG_ARCHIVE_FOLDER_FAILED = "Archive folder upload failed";
    private static final String LOG_ARCHIVE_FOLDER_NO_FILES = "Archive folder upload failed - no files provided";
    private static final String LOG_ARCHIVE_FOLDER_MISSING_STUDY_YEAR = "Archive folder upload failed - missing studyYear";
    private final UploadApplicationService uploadApplicationService;
    private final TemplateTypeResolver templateTypeResolver;
    private final UploadRequestValidator uploadRequestValidator;
    private final UploadResponseFactory uploadResponseFactory;

    public UploadController(UploadApplicationService uploadApplicationService,
                            TemplateTypeResolver templateTypeResolver,
                            UploadRequestValidator uploadRequestValidator,
                            UploadResponseFactory uploadResponseFactory) {
        this.uploadApplicationService = uploadApplicationService;
        this.templateTypeResolver = templateTypeResolver;
        this.uploadRequestValidator = uploadRequestValidator;
        this.uploadResponseFactory = uploadResponseFactory;
    }

    /**
     * Upload and process a single Excel file with questionBank questions.
     * <p>
     * Follows upload-sd.md Section 2.2 specifications.
     *
     * @param file     Excel file (.xlsx)
     * @param username Author name for the questions
     * @param courseId Course ID to associate with questionBank
     * @param name     QuestionBank short name (e.g., "Q1", "Q2")
     * @param template Template type for parsing (e.g., "Template2024", "Template2023")
     * @return Success message or error details
     */
    @Override
    public ResponseEntity<String> uploadExcelFile(
            @RequestParam(ControllerSettings.FIELD_FILE) MultipartFile file,
            @RequestParam(ControllerSettings.FIELD_USERNAME) String username,
            @RequestParam(ControllerSettings.ATTR_COURSE_ID) Long courseId,
            @RequestParam(ControllerSettings.FIELD_NAME) String name,
            @RequestParam(ControllerSettings.FIELD_TEMPLATE) String template
    ) {

        logger.atInfo().addArgument(file.getOriginalFilename()).addArgument(username).addArgument(courseId).log("uploadExcelFile called: file='{}', author='{}', courseId={}");

        return executeStringUpload(
                LOG_EXCEL_VALIDATION_FAILED,
                LOG_EXCEL_UNEXPECTED_FAILED,
                () -> {
                    ResponseEntity<String> invalidFile = badRequestIfInvalidFile(file, MSG_FILE_EMPTY);
                    if (invalidFile != null) {
                        return invalidFile;
                    }

                    TemplateResolution templateResolution = resolveTemplateOrBadRequest(template);
                    if (templateResolution.badRequest() != null) {
                        return templateResolution.badRequest();
                    }

                    // Delegate to service
                    String message = uploadApplicationService.processExcelUpload(file, username, courseId, name, templateResolution.templateType());

                    logger.atInfo().log("Excel upload completed successfully");
                    return ResponseEntity.ok(message);
                }
        );
    }

    /**
     * Upload and process a ZIP archive containing multiple Excel files.
     * <p>
     * Follows upload-sd.md Section 2.4 specifications.
     *
     * @param archive          ZIP archive file containing Excel files
     * @param courseId         Course ID to associate with questionBank
     * @param questionBankName QuestionBank name (e.g., "Midterm Exam")
     * @param studyYear        QuestionBank study year
     * @return Success message with count of imported files or error details
     */
    @Override
    public ResponseEntity<String> uploadArchiveFile(
            @RequestParam(ControllerSettings.FIELD_ARCHIVE) MultipartFile archive,
            @RequestParam(ControllerSettings.ATTR_COURSE_ID) Long courseId,
            @RequestParam(ControllerSettings.FIELD_QUESTION_BANK) String questionBankName,
            @RequestParam(ControllerSettings.ATTR_STUDY_YEAR) StudyYear studyYear
    ) {

        logger.atInfo().addArgument(archive.getOriginalFilename()).addArgument(questionBankName).addArgument(studyYear).log("uploadArchiveFile called: archive='{}', questionBank='{}', studyYear={}");

        return executeStringUpload(
                LOG_ARCHIVE_VALIDATION_FAILED,
                LOG_ARCHIVE_UNEXPECTED_FAILED,
                () -> {
                    ResponseEntity<String> invalidArchive = badRequestIfInvalidFile(archive, MSG_ARCHIVE_FILE_EMPTY);
                    if (invalidArchive != null) {
                        return invalidArchive;
                    }

                    ResponseEntity<String> invalidQuestionBank = badRequestIfInvalidText(questionBankName, MSG_QUESTION_BANK_REQUIRED);
                    if (invalidQuestionBank != null) {
                        return invalidQuestionBank;
                    }

                    // Delegate to service
                    ArchiveUploadResultDto result = uploadApplicationService.processArchiveUpload(archive, courseId, questionBankName, studyYear);

                    logger.atInfo().addArgument(result.filesProcessed()).log("Archive upload completed successfully - {} files processed");

                    return ResponseEntity.ok(result.toMessage());
                }
        );

    }

    @Override
    public ResponseEntity<ArchiveFolderUploadResultDto> uploadArchiveFolder(
            @RequestParam(ControllerSettings.FIELD_ARCHIVES) MultipartFile[] archives,
            @RequestParam(ControllerSettings.ATTR_STUDY_YEAR) StudyYear studyYear
    ) {
        int providedFiles = archives == null ? 0 : archives.length;
        logger.atInfo().addArgument(providedFiles).addArgument(studyYear).log("uploadArchiveFolder called: files={}, studyYear={}");

        ResponseEntity<ArchiveFolderUploadResultDto> invalidRequest = validateArchiveFolderRequest(archives, studyYear);
        if (invalidRequest != null) {
            return invalidRequest;
        }

        return executeArchiveFolderUpload(() -> {
            ArchiveFolderUploadResultDto result = uploadApplicationService.processArchiveFolderUpload(archives, studyYear);
            logger.atInfo().addArgument(result.getTotalArchives()).addArgument(result.getProcessedArchives()).addArgument(result.getSkippedArchives()).addArgument(result.getFailedArchives()).log(
                    "Archive folder upload completed: total={}, processed={}, skipped={}, failed={}");
            return ResponseEntity.ok(result);
        });
    }

    @Override
    public ResponseEntity<String> uploadXmlFile(
            @RequestParam(ControllerSettings.FIELD_XML) MultipartFile xml,
            @RequestParam(ControllerSettings.ATTR_COURSE_ID) Long courseId,
            @RequestParam(ControllerSettings.FIELD_QUESTION_BANK_NAME) String questionBankName,
            @RequestParam(ControllerSettings.ATTR_STUDY_YEAR) StudyYear studyYear
    ) {
        logger.atInfo().addArgument(xml.getOriginalFilename()).addArgument(questionBankName).addArgument(studyYear)
                .log("uploadXmlFile called: xml='{}', questionBank='{}', studyYear={}");

        return executeStringUpload(
                LOG_XML_VALIDATION_FAILED,
                LOG_XML_UNEXPECTED_FAILED,
                () -> {
                    ResponseEntity<String> invalidXml = badRequestIfInvalidFile(xml, MSG_XML_FILE_EMPTY);
                    if (invalidXml != null) {
                        return invalidXml;
                    }
                    ResponseEntity<String> invalidQuestionBank = badRequestIfInvalidText(questionBankName, MSG_QUESTION_BANK_REQUIRED);
                    if (invalidQuestionBank != null) {
                        return invalidQuestionBank;
                    }

                    String result = uploadApplicationService.processXmlUpload(xml, courseId, questionBankName, studyYear);
                    return ResponseEntity.ok(result);
                }
        );
    }

    private ResponseEntity<String> badRequestIfInvalidFile(MultipartFile file, String message) {
        String validationMessage = uploadRequestValidator.validateNonEmptyFile(file, message);
        if (validationMessage != null) {
            throw new InvalidRequestException(validationMessage);
        }
        return null;
        }
    private ResponseEntity<String> badRequestIfInvalidText(String value, String message) {
        String validationMessage = uploadRequestValidator.validateRequiredText(value, message);
        if (validationMessage != null) {
            throw new InvalidRequestException(validationMessage);
        }
        return null;
    }

    private TemplateResolution resolveTemplateOrBadRequest(String template) {
        try {
            return new TemplateResolution(templateTypeResolver.resolve(template), null);
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("Invalid template type", e);
        }
    }

    private ResponseEntity<String> executeStringUpload(String validationLogMessage,
                                                       String unexpectedLogMessage,
                                                       ThrowingSupplier<ResponseEntity<String>> operation) {
        try {
            return operation.get();
        } catch (ApiException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            logger.atWarn().setCause(e).log(validationLogMessage);
            throw new InvalidRequestException("Invalid upload request", e);
        } catch (Exception e) {
            logger.atError().setCause(e).log(unexpectedLogMessage);
            throw new ApiException(ApiErrorCode.INTERNAL_ERROR, "Upload failed", e);
        }
    }

    private ResponseEntity<ArchiveFolderUploadResultDto> validateArchiveFolderRequest(MultipartFile[] archives, StudyYear studyYear) {
        if (uploadRequestValidator.hasNoArchivesProvided(archives)) {
            logger.atWarn().log(LOG_ARCHIVE_FOLDER_NO_FILES);
            return uploadResponseFactory.archiveFolderBadRequest(uploadRequestValidator.emptyArchiveFolderResult());
        }
        if (uploadRequestValidator.isMissingStudyYear(studyYear)) {
            logger.atWarn().log(LOG_ARCHIVE_FOLDER_MISSING_STUDY_YEAR);
            return uploadResponseFactory.archiveFolderBadRequest(uploadRequestValidator.emptyArchiveFolderResult());
        }
        return null;
    }

    private ResponseEntity<ArchiveFolderUploadResultDto> executeArchiveFolderUpload(
            ThrowingSupplier<ResponseEntity<ArchiveFolderUploadResultDto>> operation
    ) {
        try {
            return operation.get();
        } catch (IllegalArgumentException e) {
            logger.atWarn().setCause(e).log(LOG_ARCHIVE_FOLDER_VALIDATION_FAILED);
            return uploadResponseFactory.archiveFolderBadRequest();
        } catch (Exception e) {
            logger.atError().setCause(e).log(LOG_ARCHIVE_FOLDER_FAILED);
            return uploadResponseFactory.archiveFolderInternalServerError();
        }
    }

    @FunctionalInterface
    private interface ThrowingSupplier<T> {
        T get() throws Exception;
    }

    private record TemplateResolution(TemplateType templateType, ResponseEntity<String> badRequest) {
    }
}

