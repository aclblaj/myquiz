package com.unitbv.myquiz.app.services;

import com.unitbv.myquiz.app.services.author.AuthorService;
import com.unitbv.myquiz.app.services.course.CourseService;
import com.unitbv.myquiz.app.services.question.QuestionErrorService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankService;

import com.unitbv.myquiz.app.util.MyUtil;

import com.unitbv.myquiz.app.entities.Author;
import com.unitbv.myquiz.app.entities.Question;
import com.unitbv.myquiz.app.entities.QuestionBank;
import com.unitbv.myquiz.app.entities.QuestionBankAuthor;
import com.unitbv.myquiz.app.entities.QuestionError;
import com.unitbv.myquiz.app.repositories.QuestionErrorRepository;
import com.unitbv.myquiz.app.repositories.QuestionRepository;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuestionErrorServiceTest {

    @Mock
    private QuestionErrorRepository questionErrorRepository;

    @Mock
    private QuestionRepository questionRepository;

    @Mock
    private AuthorService authorService;

    @Mock
    private QuestionBankService questionBankService;

    @Mock
    private CourseService courseService;

    @Test
    void countErrorsByAuthorAndQuestionBank_ignoresDuplicateValidationErrors() {
        QuestionErrorService service = new QuestionErrorService(
                questionErrorRepository,
                questionRepository,
                questionBankService,
                courseService
        );

        when(questionErrorRepository.findByQuestionQuestionBankAuthorQuestionBankIdAndQuestionQuestionBankAuthorAuthorId(5L, 9L))
                .thenReturn(List.of(
                        questionError(MyUtil.REFORMULATE_QUESTION_TITLE_ALREADY_EXISTS + " [Duplicate title]", 1),
                        questionError(MyUtil.MISSING_ANSWER, 2),
                        questionError(MyUtil.DATATYPE_ERROR, 3)
                ));

        int count = service.countErrorsByAuthorAndQuestionBank(9L, 5L);

        assertEquals(2, count);
    }

    @Test
    void getErrorsByQuestionBankAndAuthor_returnsOnlyNonDuplicateErrors() {
        QuestionErrorService service = new QuestionErrorService(
                questionErrorRepository,
                questionRepository,
                questionBankService,
                courseService
        );

        when(questionErrorRepository.findByQuestionQuestionBankAuthorQuestionBankIdAndQuestionQuestionBankAuthorAuthorId(5L, 9L))
                .thenReturn(List.of(
                        questionError(MyUtil.REFORMULATE_QUESTION_ANSWER_ALREADY_EXISTS + " [Duplicate answer]", 4),
                        questionError(MyUtil.MISSING_ANSWER, 5)
                ));

        var errors = service.getErrorsByQuestionBankAndAuthor(5L, 9L);

        assertEquals(1, errors.size());
        assertEquals(MyUtil.MISSING_ANSWER, errors.getFirst().getDescription());
        assertEquals(5, errors.getFirst().getRow());
    }

    @Test
    void getAuthorErrorsUsesErrorIdAsTieBreakerBeforePagination() {
        QuestionError first = questionError(MyUtil.MISSING_ANSWER, 1);
        first.setId(10L);
        QuestionError second = questionError(MyUtil.DATATYPE_ERROR, 1);
        second.setId(20L);
        QuestionError third = questionError(MyUtil.MISSING_ANSWER, 2);
        third.setId(30L);

        QuestionErrorService service = new QuestionErrorService(
                questionErrorRepository,
                questionRepository,
                questionBankService,
                courseService
        );

        when(questionErrorRepository.findByQuestionQuestionBankAuthorQuestionBankId(5L))
                .thenReturn(List.of(second, third, first));
        when(courseService.getAllCourses()).thenReturn(List.of());

        var firstPage = service.getAuthorErrors(null, null, null, 5L, 1, 1);
        var secondPage = service.getAuthorErrors(null, null, null, 5L, 2, 1);

        assertEquals(List.of(10L), firstPage.getQuestionErrors().stream().map(error -> error.getId()).toList());
        assertEquals(List.of(20L), secondPage.getQuestionErrors().stream().map(error -> error.getId()).toList());
    }

    @Test
    void getErrorById_hidesDuplicateValidationErrors() {
        QuestionErrorService service = new QuestionErrorService(
                questionErrorRepository,
                questionRepository,
                questionBankService,
                courseService
        );

        when(questionErrorRepository.findById(12L))
                .thenReturn(java.util.Optional.of(questionError(MyUtil.REFORMULATE_QUESTION_TITLE_ALREADY_EXISTS + " [Duplicate title]", 8)));

        assertNull(service.getErrorById(12L));
    }

    @Test
    void filter_rejectsMissingPayloadWithTypedValidationError() {
        QuestionErrorService service = new QuestionErrorService(
                questionErrorRepository,
                questionRepository,
                questionBankService,
                courseService
        );

        var exception = assertThrows(InvalidRequestException.class, () -> service.filter(null));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
    }

    @Test
    void resolveErrorById_mapsMissingEntityToTypedNotFoundError() {
        QuestionErrorService service = new QuestionErrorService(
                questionErrorRepository,
                questionRepository,
                questionBankService,
                courseService
        );
        when(questionErrorRepository.findById(42L)).thenReturn(java.util.Optional.empty());

        var exception = assertThrows(ResourceNotFoundException.class, () -> service.resolveErrorById(42L));

        assertEquals(ApiErrorCode.RESOURCE_NOT_FOUND, exception.getErrorCode());
    }

    private QuestionError questionError(String description, int rowNumber) {
        Author author = new Author();
        author.setId(9L);
        author.setName("Author A");

        QuestionBank questionBank = new QuestionBank();
        questionBank.setId(5L);
        questionBank.setName("QB");

        QuestionBankAuthor questionBankAuthor = new QuestionBankAuthor();
        questionBankAuthor.setId(15L);
        questionBankAuthor.setAuthor(author);
        questionBankAuthor.setQuestionBank(questionBank);

        Question question = new Question();
        question.setId((long) rowNumber);
        question.setCrtNo(rowNumber);
        question.setQuestionBankAuthor(questionBankAuthor);

        return new QuestionError(question, description, rowNumber);
    }
}

