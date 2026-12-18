package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.api.dto.AuthorSummaryDto;
import com.unitbv.myquiz.api.dto.CourseDto;
import com.unitbv.myquiz.api.dto.DuplicateUnlinkRequestDto;
import com.unitbv.myquiz.api.dto.QuestionBankDto;
import com.unitbv.myquiz.api.dto.QuestionCorrectionDto;
import com.unitbv.myquiz.api.dto.QuestionDto;
import com.unitbv.myquiz.api.dto.QuestionFilterRequestDto;
import com.unitbv.myquiz.api.dto.QuestionFilterResponseDto;
import com.unitbv.myquiz.api.dto.QuestionUpsertDto;
import com.unitbv.myquiz.api.types.QuestionType;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.app.entities.QuestionBankAuthor;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.exception.DependencyUnavailableException;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import com.unitbv.myquiz.app.services.author.AuthorService;
import com.unitbv.myquiz.app.services.course.CourseService;
import com.unitbv.myquiz.app.services.filter.FilterOptionsService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankAuthorService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankService;
import com.unitbv.myquiz.app.services.question.QuestionCorrectionService;
import com.unitbv.myquiz.app.services.question.QuestionService;
import com.unitbv.myquiz.app.services.duplicate.DuplicateUnlinkResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuestionControllerTest {

    @Mock
    private QuestionService questionService;
    @Mock
    private AuthorService authorService;
    @Mock
    private CourseService courseService;
    @Mock
    private QuestionBankService questionBankService;
    @Mock
    private QuestionBankAuthorService questionBankAuthorService;
    @Mock
    private QuestionCorrectionService questionCorrectionService;
    @Mock
    private FilterOptionsService filterOptionsService;

    private QuestionController controller;

    @BeforeEach
    void setUp() {
        controller = new QuestionController(
                questionService,
                authorService,
                courseService,
                questionBankService,
                questionBankAuthorService,
                questionCorrectionService,
                filterOptionsService
        );
    }

    @Test
    void updateQuestion_returnsBadRequestWhenPayloadMissing() {
        var exception = assertThrows(InvalidRequestException.class, () -> controller.updateQuestion(5L, null));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
        verifyNoInteractions(questionService);
    }

    @Test
    void correctGrammar_returnsBadRequestWhenPayloadMissing() {
        var exception = assertThrows(InvalidRequestException.class, () -> controller.correctGrammar(7L, null));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
        verifyNoInteractions(questionCorrectionService);
    }

    @Test
    void correctGrammar_propagatesTypedDependencyFailure() {
        when(questionCorrectionService.correctGrammar(any()))
                .thenThrow(new DependencyUnavailableException("remote failure", null));

        var exception = assertThrows(DependencyUnavailableException.class,
                () -> controller.correctGrammar(7L, new QuestionCorrectionDto()));

        assertEquals(ApiErrorCode.DEPENDENCY_UNAVAILABLE, exception.getErrorCode());
    }

    @Test
    void getSampleQuestion_throwsTypedValidationExceptionForUnknownType() {
        var exception = assertThrows(InvalidRequestException.class,
                () -> controller.getSampleQuestion("not-a-type"));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
    }

    @Test
    void getQuestionById_throwsTypedNotFoundExceptionWhenServiceReturnsNull() {
        when(questionService.getQuestionById(42L)).thenReturn(null);

        var exception = assertThrows(ResourceNotFoundException.class, () -> controller.getQuestionById(42L));

        assertEquals(ApiErrorCode.QUESTION_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void createQuestion_throwsTypedValidationExceptionWhenPayloadMissing() {
        var exception = assertThrows(InvalidRequestException.class, () -> controller.createQuestion(null));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
        verifyNoInteractions(questionService);
    }

    @Test
    void updateQuestion_throwsTypedNotFoundExceptionWhenServiceReturnsNull() {
        QuestionUpsertDto payload = new QuestionUpsertDto();
        when(questionService.updateQuestion(42L, payload)).thenReturn(null);

        var exception = assertThrows(ResourceNotFoundException.class, () -> controller.updateQuestion(42L, payload));

        assertEquals(ApiErrorCode.QUESTION_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void deleteQuestion_throwsTypedNotFoundExceptionWhenServiceReturnsFalse() {
        when(questionService.deleteQuestion(42L)).thenReturn(false);

        var exception = assertThrows(ResourceNotFoundException.class, () -> controller.deleteQuestion(42L));

        assertEquals(ApiErrorCode.QUESTION_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void getQuestionDuplicates_throwsTypedNotFoundExceptionWhenServiceReturnsNull() {
        when(questionService.getQuestionWithDuplicates(42L)).thenReturn(null);

        var exception = assertThrows(ResourceNotFoundException.class, () -> controller.getQuestionDuplicates(42L));

        assertEquals(ApiErrorCode.QUESTION_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void removeQuestionDuplicates_throwsTypedValidationExceptionWhenSelectionMissing() {
        var exception = assertThrows(InvalidRequestException.class, () -> controller.removeQuestionDuplicates(42L, null));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
        verifyNoInteractions(questionService);
    }

    @Test
    void removeQuestionDuplicates_throwsTypedNotFoundExceptionWhenQuestionIsMissing() {
        DuplicateUnlinkRequestDto selection = new DuplicateUnlinkRequestDto();
        selection.setDuplicateQuestionIds(List.of(7L));
        when(questionService.removeDuplicationLinks(42L, selection.getDuplicateQuestionIds()))
                .thenReturn(DuplicateUnlinkResult.questionNotFound());

        var exception = assertThrows(ResourceNotFoundException.class,
                () -> controller.removeQuestionDuplicates(42L, selection));

        assertEquals(ApiErrorCode.QUESTION_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void removeAllQuestionDuplicates_throwsTypedNotFoundExceptionWhenQuestionIsMissing() {
        when(questionService.removeAllDuplicationLinks(42L)).thenReturn(DuplicateUnlinkResult.questionNotFound());

        var exception = assertThrows(ResourceNotFoundException.class,
                () -> controller.removeAllQuestionDuplicates(42L));

        assertEquals(ApiErrorCode.QUESTION_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void deleteDuplicateQuestion_throwsTypedNotFoundExceptionWhenQuestionIsMissing() {
        when(questionService.removeDuplicateQuestion(42L)).thenReturn(false);

        var exception = assertThrows(ResourceNotFoundException.class,
                () -> controller.deleteDuplicateQuestion(42L));

        assertEquals(ApiErrorCode.QUESTION_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void getQuestionsWithDuplicatesInCourse_throwsTypedValidationExceptionWhenCourseMissing() {
        var exception = assertThrows(InvalidRequestException.class,
                () -> controller.getQuestionsWithDuplicatesInCourse(" "));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
        verifyNoInteractions(questionService);
    }

    @Test
    void getQuestionsByAuthorAndQuestionBank_buildsSharedFilterResponse() {
        QuestionBankDto questionBankDto = new QuestionBankDto();
        questionBankDto.setId(11L);
        questionBankDto.setName("Core bank");
        questionBankDto.setCourse("Networks");
        questionBankDto.setCourseId(42L);

        QuestionBankAuthor questionBankAuthor = new QuestionBankAuthor();
        questionBankAuthor.setId(77L);

        QuestionDto questionDto = new QuestionDto();
        questionDto.setId(101L);
        questionDto.setTitle("Q1");
        questionDto.setText("Question text");
        questionDto.setType(QuestionType.MULTICHOICE);

        when(questionBankAuthorService.getQuestionBankAuthorByQuestionBankIdAndAuthorId(11L, 9L))
                .thenReturn(Optional.of(questionBankAuthor));
        when(questionBankService.getQuestionBankById(11L)).thenReturn(questionBankDto);
        when(questionService.getQuestionDtosForQuestionBankAuthor(77L)).thenReturn(List.of(questionDto));
        when(authorService.getAuthorsByCourse("Networks")).thenReturn(List.of(AuthorSummaryDto.builder().id(9L).name("Alice").build()));
        CourseDto courseDto = new CourseDto();
        courseDto.setId(42L);
        courseDto.setCourse("Networks");
        when(courseService.getAllCourses()).thenReturn(List.of(courseDto));

        var response = controller.getQuestionsByAuthorAndQuestionBank(9L, 11L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        QuestionFilterResponseDto body = response.getBody();
        assertNotNull(body);
        assertEquals(1, body.getQuestions().size());
        assertEquals(9L, body.getSelectedAuthorId());
        assertEquals("Networks", body.getSelectedCourse());
        assertEquals(1, body.getAuthors().size());
        assertEquals(1, body.getAllCourses().size());
        assertEquals("Networks", body.getAllCourses().getFirst().getName());
    }

    @Test
    void listQuestionsFiltered_resolvesCourseFromQuestionBankWhenCourseMissing() {
        QuestionFilterRequestDto request = new QuestionFilterRequestDto();
        request.setAuthorId(202L);
        request.setQuestionBankId(24L);

        QuestionBankDto questionBankDto = new QuestionBankDto();
        questionBankDto.setId(24L);
        questionBankDto.setCourse("Databases");
        questionBankDto.setCourseId(10L);

        QuestionFilterResponseDto serviceResponse = new QuestionFilterResponseDto();
        serviceResponse.setQuestions(List.of());

        when(questionBankService.getQuestionBankById(24L)).thenReturn(questionBankDto);
        when(questionService.getQuestionsFiltered("Databases", 202L, 1, 10, 24L, null)).thenReturn(serviceResponse);

        var response = controller.listQuestionsFiltered(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(10L, response.getBody().getSelectedCourseId());
        verify(questionService).getQuestionsFiltered(eq("Databases"), eq(202L), eq(1), eq(10), eq(24L), isNull());
    }

    @Test
    void getQuestionsByQuestionBankId_throwsTypedNotFoundWhenQuestionBankIsMissing() {
        when(questionBankService.getQuestionBankById(24L)).thenReturn(null);

        var exception = assertThrows(ResourceNotFoundException.class,
                () -> controller.getQuestionsByQuestionBankId(24L));

        assertEquals(ApiErrorCode.QUESTION_BANK_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void listQuestionsFiltered_throwsTypedNotFoundWhenCourseIdIsMissing() {
        QuestionFilterRequestDto request = new QuestionFilterRequestDto();
        request.setCourseId(10L);
        when(courseService.getCourseName(10L)).thenReturn(null);

        var exception = assertThrows(ResourceNotFoundException.class,
                () -> controller.listQuestionsFiltered(request));

        assertEquals(ApiErrorCode.COURSE_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void getQuestionsByAuthorAndQuestionBank_throwsTypedNotFoundWhenAssociationIsMissing() {
        when(questionBankAuthorService.getQuestionBankAuthorByQuestionBankIdAndAuthorId(11L, 9L))
                .thenReturn(Optional.empty());

        var exception = assertThrows(ResourceNotFoundException.class,
                () -> controller.getQuestionsByAuthorAndQuestionBank(9L, 11L));

        assertEquals(ApiErrorCode.RESOURCE_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void listQuestionsFiltered_throwsTypedValidationWhenPayloadIsMissing() {
        var exception = assertThrows(InvalidRequestException.class,
                () -> controller.listQuestionsFiltered(null));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
        verifyNoInteractions(questionService, courseService, questionBankService);
    }
}
