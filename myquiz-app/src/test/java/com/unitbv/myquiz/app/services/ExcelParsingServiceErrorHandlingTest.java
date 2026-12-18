package com.unitbv.myquiz.app.services;

import com.unitbv.myquiz.app.services.author.AuthorService;
import com.unitbv.myquiz.app.services.importing.CellConversionService;
import com.unitbv.myquiz.app.services.importing.ExcelParsingService;
import com.unitbv.myquiz.app.services.importing.QuestionWeightValidationService;
import com.unitbv.myquiz.app.services.question.QuestionErrorService;

import com.unitbv.myquiz.app.entities.Author;
import com.unitbv.myquiz.app.entities.QuestionBank;
import com.unitbv.myquiz.app.entities.QuestionBankAuthor;
import com.unitbv.myquiz.app.repositories.QuestionBankAuthorRepository;
import com.unitbv.myquiz.api.types.TemplateType;
import com.unitbv.myquiz.app.util.InputTemplate;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExcelParsingServiceErrorHandlingTest {

    private static final String SAFE_PROCESSING_ERROR = "Error: Could not process Excel file";

    @Mock
    private QuestionWeightValidationService weightValidationService;

    @Mock
    private CellConversionService cellConversionService;

    @Mock
    private QuestionErrorService questionErrorService;

    @Mock
    private QuestionBankAuthorRepository questionBankAuthorRepository;

    @Mock
    private AuthorService authorService;

    @TempDir
    Path tempDir;

    @Test
    void invalidExtensionReturnsControlledMessageWithoutPath() throws IOException {
        Path invalidFile = Files.writeString(tempDir.resolve("author-questions.txt"), "not an Excel file");
        ExcelParsingService service = service();

        String result = service.parseFileSheets(new QuestionBank(), new Author(), invalidFile);

        assertEquals(SAFE_PROCESSING_ERROR, result);
        verifyNoInteractions(questionBankAuthorRepository, questionErrorService);
    }

    @Test
    void malformedWorkbookReturnsControlledMessageWithoutParserDetails() throws IOException {
        Path malformedWorkbook = Files.write(tempDir.resolve("author-questions.xlsx"),
                "not an xlsx workbook".getBytes(StandardCharsets.UTF_8));
        ExcelParsingService service = service();

        String result = service.parseFileSheets(new QuestionBank(), new Author(), malformedWorkbook);

        assertEquals(SAFE_PROCESSING_ERROR, result);
    }

    @Test
    void failedMinimumQuestionValidationKeepsControlledResult() throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            QuestionBankAuthor questionBankAuthor = new QuestionBankAuthor();
            Author author = new Author();
            author.setName("Test author");
            questionBankAuthor.setAuthor(author);
            questionBankAuthor.setTemplateType(TemplateType.Template2024);
            when(weightValidationService.validateMinimumQuestions(
                    workbook.createSheet("questions"), questionBankAuthor)).thenReturn(false);

            var sheet = workbook.getSheet("questions");
            String result = service().processMultichoiceSheet(
                    questionBankAuthor, sheet, new InputTemplate(TemplateType.Template2024));

            assertEquals("error parsing file", result);
        }
    }

    private ExcelParsingService service() {
        return new ExcelParsingService(weightValidationService, cellConversionService,
                questionErrorService, questionBankAuthorRepository, authorService);
    }
}
