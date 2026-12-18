package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.app.exception.ApiException;
import com.unitbv.myquiz.app.services.duplicate.QuestionDuplicateLinkService;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class QuestionDuplicateControllerTest {

    @Mock
    private QuestionDuplicateLinkService duplicateLinkService;

    @Test
    void resolveDuplicate_returnsNoContentOnSuccess() {
        ResponseEntity<Void> response = controller().resolveDuplicate(42L);

        assertEquals(204, response.getStatusCode().value());
        verify(duplicateLinkService).markDuplicateResolved(42L);
    }

    @Test
    void resolveDuplicate_propagatesNotFoundCode() {
        doThrow(new ResourceNotFoundException(ApiErrorCode.RESOURCE_NOT_FOUND, "internal duplicate id=42"))
                .when(duplicateLinkService).markDuplicateResolved(42L);

        ApiException exception = assertThrows(ApiException.class,
                () -> controller().resolveDuplicate(42L));

        assertEquals(ApiErrorCode.RESOURCE_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void resolveDuplicate_propagatesInvalidArgumentCode() {
        doThrow(new ApiException(ApiErrorCode.INVALID_ARGUMENT, "internal null id"))
                .when(duplicateLinkService).markDuplicateResolved(null);

        ApiException exception = assertThrows(ApiException.class,
                () -> controller().resolveDuplicate(null));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
    }

    private QuestionDuplicateController controller() {
        return new QuestionDuplicateController(duplicateLinkService);
    }
}
