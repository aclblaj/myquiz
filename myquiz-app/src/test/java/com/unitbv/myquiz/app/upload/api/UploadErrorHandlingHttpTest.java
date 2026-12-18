package com.unitbv.myquiz.app.upload.api;

import com.unitbv.myquiz.api.types.TemplateType;
import com.unitbv.myquiz.api.types.StudyYear;
import com.unitbv.myquiz.api.dto.ArchiveFolderUploadResultDto;
import com.unitbv.myquiz.app.exception.GlobalApiExceptionHandler;
import com.unitbv.myquiz.app.exception.ProblemDetailFactory;
import com.unitbv.myquiz.app.exception.PublicErrorCatalog;
import com.unitbv.myquiz.app.exception.RequestCorrelationFilter;
import com.unitbv.myquiz.app.upload.api.support.TemplateTypeResolver;
import com.unitbv.myquiz.app.upload.api.support.UploadRequestValidator;
import com.unitbv.myquiz.app.upload.api.support.UploadResponseFactory;
import com.unitbv.myquiz.app.upload.application.UploadApplicationService;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;

import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class UploadErrorHandlingHttpTest {

    private MockMvc mockMvc;

    @Mock
    private UploadApplicationService uploadApplicationService;

    @Mock
    private TemplateTypeResolver templateTypeResolver;

    @Mock
    private UploadRequestValidator uploadRequestValidator;

    @Mock
    private UploadResponseFactory uploadResponseFactory;

    @BeforeEach
    void setUp() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("error.invalid-argument.title", Locale.ENGLISH, "Invalid request");
        messages.addMessage("error.invalid-argument.detail", Locale.ENGLISH, "The request contains an invalid value.");
        messages.addMessage("error.internal-error.title", Locale.ENGLISH, "Internal server error");
        messages.addMessage("error.internal-error.detail", Locale.ENGLISH, "The server could not complete the request.");

        GlobalApiExceptionHandler advice = new GlobalApiExceptionHandler(
                new ProblemDetailFactory(new PublicErrorCatalog(messages)));
        UploadController controller = new UploadController(
                uploadApplicationService, templateTypeResolver, uploadRequestValidator, uploadResponseFactory);

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(advice)
                .addFilters(new RequestCorrelationFilter())
                .build();
    }

    @Test
    void emptyExcelFileUsesCentralInvalidArgumentProblemDetail() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "empty.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[0]);
        when(uploadRequestValidator.validateNonEmptyFile(org.mockito.ArgumentMatchers.same(file), eq("File is empty")))
                .thenReturn("File is empty");

        mockMvc.perform(multipart("/api/upload/excel")
                        .file(file)
                        .param("username", "alice")
                        .param("courseId", "42")
                        .param("name", "Basics")
                        .param("template", "template2024")
                        .header(RequestCorrelationFilter.HEADER_NAME, "upload-invalid-1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.INVALID_ARGUMENT.name()))
                .andExpect(jsonPath("$.traceId").value("upload-invalid-1"));
    }

    @Test
    void unexpectedExcelFailureUsesCentralInternalProblemDetail() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "questions.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "content".getBytes());
        when(uploadRequestValidator.validateNonEmptyFile(org.mockito.ArgumentMatchers.same(file), eq("File is empty")))
                .thenReturn(null);
        when(templateTypeResolver.resolve("template2024")).thenReturn(TemplateType.Template2024);
        when(uploadApplicationService.processExcelUpload(file, "alice", 42L, "Basics", TemplateType.Template2024))
                .thenThrow(new IllegalStateException("database details"));

        mockMvc.perform(multipart("/api/upload/excel")
                        .file(file)
                        .param("username", "alice")
                        .param("courseId", "42")
                        .param("name", "Basics")
                        .param("template", "template2024")
                        .header(RequestCorrelationFilter.HEADER_NAME, "upload-internal-1"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.INTERNAL_ERROR.name()))
                .andExpect(jsonPath("$.traceId").value("upload-internal-1"));
    }

    @Test
    void folderUploadPreservesAggregatedSuccessContract() throws Exception {
        MockMultipartFile firstArchive = new MockMultipartFile(
                "archives", "first.zip", "application/zip", "zip-content".getBytes());
        ArchiveFolderUploadResultDto result = new ArchiveFolderUploadResultDto();
        result.setTotalArchives(1);
        result.setProcessedArchives(1);
        when(uploadRequestValidator.hasNoArchivesProvided(any(MultipartFile[].class))).thenReturn(false);
        when(uploadRequestValidator.isMissingStudyYear(StudyYear.Y2025_2026)).thenReturn(false);
        when(uploadApplicationService.processArchiveFolderUpload(any(MultipartFile[].class), eq(StudyYear.Y2025_2026)))
                .thenReturn(result);

        mockMvc.perform(multipart("/api/upload/archive-folder")
                        .file(firstArchive)
                        .param("studyYear", "Y2025_2026")
                        .header(RequestCorrelationFilter.HEADER_NAME, "upload-folder-200"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.totalArchives").value(1))
                .andExpect(jsonPath("$.processedArchives").value(1));
    }

    @Test
    void folderUploadValidationPreservesSpecialAggregated400Contract() throws Exception {
        MockMultipartFile firstArchive = new MockMultipartFile(
                "archives", "first.zip", "application/zip", new byte[0]);
        ArchiveFolderUploadResultDto emptyResult = new ArchiveFolderUploadResultDto();
        when(uploadRequestValidator.hasNoArchivesProvided(any(MultipartFile[].class))).thenReturn(true);
        when(uploadRequestValidator.emptyArchiveFolderResult()).thenReturn(emptyResult);
        when(uploadResponseFactory.archiveFolderBadRequest(emptyResult))
                .thenReturn(ResponseEntity.badRequest().body(emptyResult));

        mockMvc.perform(multipart("/api/upload/archive-folder")
                        .file(firstArchive)
                        .param("studyYear", "Y2025_2026")
                        .header(RequestCorrelationFilter.HEADER_NAME, "upload-folder-400"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.totalArchives").value(0))
                .andExpect(jsonPath("$.items").isArray());
    }
}
