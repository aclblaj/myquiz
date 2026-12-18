package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.api.dto.QuestionErrorDto;
import com.unitbv.myquiz.api.dto.QuestionErrorFilterRequestDto;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.services.question.QuestionErrorService;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuestionErrorControllerTest {

    @Mock
    private QuestionErrorService questionErrorService;

    @Test
    void filterErrors_propagatesTypedValidationException() {
        when(questionErrorService.filter(null))
                .thenThrow(new InvalidRequestException("question error filter payload is required"));
        QuestionErrorController controller = new QuestionErrorController(questionErrorService);

        var exception = assertThrows(InvalidRequestException.class,
                () -> controller.filterErrors(null));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
    }

    @Test
    void deleteError_mapsMissingErrorToTypedNotFoundException() {
        when(questionErrorService.deleteErrorById(42L)).thenReturn(false);
        QuestionErrorController controller = new QuestionErrorController(questionErrorService);

        var exception = assertThrows(ResourceNotFoundException.class,
                () -> controller.deleteError(42L));

        assertEquals(ApiErrorCode.RESOURCE_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void getErrorById_mapsNullResultToTypedNotFoundException() {
        when(questionErrorService.getErrorById(42L)).thenReturn(null);
        QuestionErrorController controller = new QuestionErrorController(questionErrorService);

        var exception = assertThrows(ResourceNotFoundException.class,
                () -> controller.getErrorById(42L));

        assertEquals(ApiErrorCode.RESOURCE_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void getAllErrors_preservesSuccessfulListResponse() {
        when(questionErrorService.getAllErrors()).thenReturn(List.of(new QuestionErrorDto()));
        QuestionErrorController controller = new QuestionErrorController(questionErrorService);

        var response = controller.getAllErrors();

        assertEquals(1, response.getBody().size());
    }
}
