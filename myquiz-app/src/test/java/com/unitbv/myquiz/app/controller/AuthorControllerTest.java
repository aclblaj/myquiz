package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.services.author.AuthorService;
import com.unitbv.myquiz.app.services.course.CourseService;
import com.unitbv.myquiz.app.services.filter.FilterOptionsService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankAuthorService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankService;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthorControllerTest {

    private final AuthorService authorService = mock(AuthorService.class);

    private AuthorController controller() {
        return new AuthorController(
                authorService,
                mock(QuestionBankAuthorService.class),
                mock(QuestionBankService.class),
                mock(CourseService.class),
                mock(FilterOptionsService.class));
    }

    @Test
    void getAuthorByIdMapsMissingResultToAuthorNotFound() {
        when(authorService.getAuthorById(42L)).thenReturn(null);

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class,
                () -> controller().getAuthorById(42L));

        assertEquals(ApiErrorCode.AUTHOR_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void getAuthorByNameMapsMissingResultToAuthorNotFound() {
        when(authorService.getAuthorByName("Missing Author")).thenReturn(null);

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class,
                () -> controller().getAuthorByName("Missing Author"));

        assertEquals(ApiErrorCode.AUTHOR_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void getAuthorDetailsMapsMissingResultToAuthorNotFound() {
        when(authorService.getAuthorDetails(42L)).thenReturn(null);

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class,
                () -> controller().getAuthorDetails(42L));

        assertEquals(ApiErrorCode.AUTHOR_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void deleteAuthorMapsMissingResultToAuthorNotFound() {
        when(authorService.getAuthorById(42L)).thenReturn(null);

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class,
                () -> controller().deleteAuthor(42L));

        assertEquals(ApiErrorCode.AUTHOR_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void createAuthorRejectsMissingPayload() {
        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> controller().createAuthor(null));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
    }

    @Test
    void getAuthorByIdRejectsMissingIdentifier() {
        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> controller().getAuthorById(null));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
    }
}
