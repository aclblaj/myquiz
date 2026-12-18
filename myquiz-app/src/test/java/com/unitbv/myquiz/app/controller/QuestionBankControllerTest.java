package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.api.dto.QuestionBankDto;
import com.unitbv.myquiz.api.dto.QuestionBankFilterResponseDto;
import com.unitbv.myquiz.api.dto.QuestionBankUpsertDto;
import com.unitbv.myquiz.api.types.StudyYear;
import com.unitbv.myquiz.app.entities.QuestionBank;
import com.unitbv.myquiz.app.exception.ApiException;
import com.unitbv.myquiz.app.services.files.ExportService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankService;
import com.unitbv.myquiz.app.services.question.QuestionErrorService;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuestionBankControllerTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Mock
    private QuestionBankService questionBankService;
    @Mock
    private QuestionErrorService questionErrorService;
    @Mock
    private ExportService exportService;

    @Test
    void getQuestionBankById_propagatesTypedNotFound() {
        QuestionBankController controller = controller();
        when(questionBankService.getQuestionBankById(42L))
                .thenThrow(new ResourceNotFoundException(ApiErrorCode.QUESTION_BANK_NOT_FOUND, "internal id=42"));

        ApiException exception = assertThrows(ApiException.class, () -> controller.getQuestionBankById(42L));

        assertEquals(ApiErrorCode.QUESTION_BANK_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void createQuestionBank_nullPayload_isInvalidArgument() {
        ApiException exception = assertThrows(ApiException.class,
                () -> controller().createQuestionBank(null));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
    }

    @Test
    void updateQuestionBank_nullServiceResult_isQuestionBankNotFound() {
        QuestionBankUpsertDto payload = new QuestionBankUpsertDto();
        payload.setCourse("Course");
        payload.setName("Bank");
        payload.setStudyYear(StudyYear.Y2024_2025);
        when(questionBankService.updateQuestionBank(42L, "Course", "Bank", StudyYear.Y2024_2025))
                .thenReturn(null);

        ApiException exception = assertThrows(ApiException.class,
                () -> controller().updateQuestionBank(42L, payload));

        assertEquals(ApiErrorCode.QUESTION_BANK_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void getQuestionBanksByCourseId_propagatesCourseNotFound() {
        when(questionBankService.getQuestionBanksByCourseId(7L))
                .thenThrow(new ResourceNotFoundException(ApiErrorCode.COURSE_NOT_FOUND, "internal course=7"));

        ApiException exception = assertThrows(ApiException.class,
                () -> controller().getQuestionBanksByCourseId(7L));

        assertEquals(ApiErrorCode.COURSE_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void filterQuestionBanks_delegatesSuccessfulResponse() {
        QuestionBankFilterResponseDto result = new QuestionBankFilterResponseDto();
        result.setQuestionBanks(List.of());
        when(questionBankService.filterQuestionBanks(null)).thenReturn(result);

        ResponseEntity<QuestionBankFilterResponseDto> response = controller().filterQuestionBanks(null);

        assertEquals(200, response.getStatusCode().value());
        assertEquals(result, response.getBody());
        verify(questionBankService).filterQuestionBanks(null);
    }

    @Test
    void csvExport_rethrowsTypedQuestionBankError() {
        when(questionBankService.getQuestionBankById(42L))
                .thenThrow(new ResourceNotFoundException(ApiErrorCode.QUESTION_BANK_NOT_FOUND, "internal id=42"));

        ApiException exception = assertThrows(ApiException.class,
                () -> controller().exportQuestionBankToCsv(42L));

        assertEquals(ApiErrorCode.QUESTION_BANK_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void csvExport_doesNotReplaceUnexpectedFailureWithEmptyHttpResponse() {
        when(questionBankService.getQuestionBankById(42L))
                .thenThrow(new IllegalStateException("database details"));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> controller().exportQuestionBankToCsv(42L));

        assertEquals("database details", exception.getMessage());
    }

    @Test
    void xmlExport_withoutPermissionUsesCentralAccessDeniedError() {
        com.unitbv.myquiz.app.controller.QuestionBankController controller = controller();

        ApiException exception = assertThrows(ApiException.class,
                () -> controller.exportQuestionBankToXml(42L));

        assertEquals(ApiErrorCode.ACCESS_DENIED, exception.getErrorCode());
        verify(questionBankService, org.mockito.Mockito.never()).getQuestionBankById(42L);
    }

    @Test
    void csvExport_successKeepsDownloadContract() {
        QuestionBankDto questionBank = new QuestionBankDto();
        questionBank.setCourse("Algorithms");
        questionBank.setName("Basics");
        questionBank.setStudyYear(StudyYear.Y2024_2025);
        when(questionBankService.getQuestionBankById(42L)).thenReturn(questionBank);
        when(questionBankService.getQuestionsByQuestionBankId(42L)).thenReturn(List.of());

        ResponseEntity<byte[]> response = controller().exportQuestionBankToCsv(42L);

        assertEquals(200, response.getStatusCode().value());
        assertEquals("text/csv;charset=UTF-8", response.getHeaders().getFirst("Content-Type"));
        assertEquals("attachment; filename=Algorithms_Basics_2024-2025_MC.csv",
                response.getHeaders().getFirst("Content-Disposition"));
        assertArrayEquals("\uFEFFNr.,Curs,Titlu intrebare,Text intrebare,PR1,Raspuns 1,PR2,Raspuns 2,PR3,Raspuns 3,PR4,Raspuns 4, Feedback\n"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8), response.getBody());
    }

    @Test
    void tfExport_successKeepsCsvDownloadContract() {
        QuestionBankDto questionBank = new QuestionBankDto();
        questionBank.setCourse("Algorithms");
        questionBank.setName("Basics");
        questionBank.setStudyYear(StudyYear.Y2024_2025);
        when(questionBankService.getQuestionBankById(42L)).thenReturn(questionBank);
        when(questionBankService.getQuestionsByQuestionBankId(42L)).thenReturn(List.of());

        ResponseEntity<byte[]> response = controller().exportQuestionBankToCsvTF(42L);

        assertEquals(200, response.getStatusCode().value());
        assertEquals("text/csv;charset=UTF-8", response.getHeaders().getFirst("Content-Type"));
        assertEquals("attachment; filename=Algorithms_Basics_2024-2025_TF.csv",
                response.getHeaders().getFirst("Content-Disposition"));
        assertArrayEquals("\uFEFFNr.,Curs,Titlu,Text intrebare (afirmatie),TRUE,FALSE,Feedback\n"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8), response.getBody());
    }

    @Test
    void xmlExport_successKeepsXmlDownloadContract() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "tester", "n/a", List.of(new SimpleGrantedAuthority("EXPORT_XML"))));
        QuestionBankDto questionBank = new QuestionBankDto();
        questionBank.setCourse("Algorithms");
        questionBank.setName("Basics");
        questionBank.setStudyYear(StudyYear.Y2024_2025);
        when(questionBankService.getQuestionBankById(42L)).thenReturn(questionBank);
        when(exportService.generateQuestionBankXml("Algorithms-Basics", 42L)).thenReturn("<questions/>");

        ResponseEntity<byte[]> response = controller().exportQuestionBankToXml(42L);

        assertEquals(200, response.getStatusCode().value());
        assertEquals("application/xml", response.getHeaders().getFirst("Content-Type"));
        assertEquals("attachment; filename=Algorithms_Basics_2024-2025.xml",
                response.getHeaders().getFirst("Content-Disposition"));
        assertArrayEquals("<questions/>".getBytes(java.nio.charset.StandardCharsets.UTF_8), response.getBody());
    }

    private QuestionBankController controller() {
        return new QuestionBankController(questionBankService, questionErrorService, exportService);
    }
}
