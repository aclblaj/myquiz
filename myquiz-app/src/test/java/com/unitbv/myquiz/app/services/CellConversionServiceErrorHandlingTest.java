package com.unitbv.myquiz.app.services;

import com.unitbv.myquiz.app.services.importing.CellConversionService;
import com.unitbv.myquiz.app.services.importing.EncodingSevice;
import com.unitbv.myquiz.app.services.question.QuestionErrorService;
import com.unitbv.myquiz.app.services.question.TextProcessingService;

import com.unitbv.myquiz.app.util.MyUtil;

import com.unitbv.myquiz.app.entities.Question;
import com.unitbv.myquiz.app.entities.QuestionBankAuthor;
import org.apache.poi.ss.usermodel.Cell;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

@ExtendWith(MockitoExtension.class)
class CellConversionServiceErrorHandlingTest {

    @Mock
    private QuestionErrorService questionErrorService;

    @Mock
    private EncodingSevice encodingSevice;

    @Mock
    private TextProcessingService textProcessingService;

    @Mock
    private QuestionBankAuthor questionBankAuthor;

    @Mock
    private Cell cell;

    @Test
    void unexpectedNumericConversionStoresOnlySafeMessage() {
        doThrow(new IllegalStateException("database secret")).when(cell).getCellType();

        CellConversionService service = new CellConversionService(
                questionErrorService, encodingSevice, textProcessingService);

        service.convertCellToDouble(questionBankAuthor, cell, new Question());

        verify(questionErrorService).addAuthorError(
                eq(questionBankAuthor), any(Question.class), eq(MyUtil.DATATYPE_ERROR));
        verifyNoMoreInteractions(questionErrorService);
    }

    @Test
    void unexpectedTextConversionStoresOnlySafeMessage() {
        doThrow(new IllegalStateException("database secret")).when(cell).getCellType();

        CellConversionService service = new CellConversionService(
                questionErrorService, encodingSevice, textProcessingService);

        service.getValueAsString(questionBankAuthor, cell, new Question());

        verify(questionErrorService).addAuthorError(
                eq(questionBankAuthor), any(Question.class), eq(MyUtil.DATATYPE_ERROR));
        verifyNoMoreInteractions(questionErrorService);
    }
}
