package com.unitbv.myquiz.app.services;

import com.unitbv.myquiz.app.services.course.CourseService;
import com.unitbv.myquiz.app.services.duplicate.QuestionDuplicationService;
import com.unitbv.myquiz.app.services.files.FileService;
import com.unitbv.myquiz.app.services.importing.EncodingSevice;
import com.unitbv.myquiz.app.services.question.QuestionErrorService;
import com.unitbv.myquiz.app.services.question.QuestionService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankService;

import com.unitbv.myquiz.api.dto.CourseDto;
import com.unitbv.myquiz.api.dto.DuplicateRecomputeSummaryDto;
import com.unitbv.myquiz.api.dto.AuthorUpsertDto;
import com.unitbv.myquiz.api.dto.QuestionDto;
import com.unitbv.myquiz.api.dto.QuestionFilterResponseDto;
import com.unitbv.myquiz.api.dto.QuestionUpsertDto;
import com.unitbv.myquiz.api.types.QuestionType;
import com.unitbv.myquiz.api.types.StudyYear;
import com.unitbv.myquiz.app.entities.Author;
import com.unitbv.myquiz.app.entities.Question;
import com.unitbv.myquiz.app.entities.QuestionBank;
import com.unitbv.myquiz.app.entities.QuestionBankAuthor;
import com.unitbv.myquiz.app.repositories.QuestionRepository;
import com.unitbv.myquiz.app.specifications.QuestionSpecification;
import com.unitbv.myquiz.app.testutil.ServiceTestData;
import com.unitbv.myquiz.app.testutil.TestEntityFactory;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Spring integration tests using the isolated test configuration. PostgreSQL-specific behavior
 * belongs in the dedicated Testcontainers integration-test suite.
 */
@SpringBootTest
@TestPropertySource(
        locations = "classpath:application.properties", properties = {
        "myquiz.tasks.duplicate-check.core-pool-size=80",
        "myquiz.tasks.duplicate-check.max-pool-size=80",
        "myquiz.tasks.duplicate-check.queue-capacity=20000",
        "logging.level.com.unitbv.myquiz.app.services.duplicate.QuestionDuplicationService=DEBUG"
}
)
@Transactional
class QuestionServiceTest {

    Logger logger = LoggerFactory.getLogger(QuestionServiceTest.class);

    @Autowired
    QuestionService questionService;

    @Autowired
    QuestionDuplicationService questionDuplicationService;

    @Autowired
    EncodingSevice encodingSevice;

    @Autowired
    QuestionBankService questionBankService;

    @Autowired
    QuestionErrorService questionErrorService;

    @Autowired
    CourseService courseService;

    @Autowired
    FileService fileService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    QuestionRepository questionRepository;

    @Test
    void trueFalseCreateDerivesWeightsFromTheCorrectAnswer() {
        String marker = UUID.randomUUID().toString();
        String courseName = "TF-WEIGHT-DERIVATION-" + marker;
        var fixture = testEntityFactory.createQuestionBankAuthorFixture(
                "TF Author " + marker,
                "TFA",
                "TF Bank " + marker,
                courseName,
                StudyYear.Y2026_2027,
                "synthetic-tf-test.xlsx"
        );
        QuestionUpsertDto input = new QuestionUpsertDto();
        input.setTitle("Derived scoring " + marker);
        input.setText("This statement is false.");
        input.setType(QuestionType.TRUEFALSE);
        input.setResponse1(" false ");
        input.setWeightTrue(75.0);
        input.setWeightFalse(25.0);
        input.setQuestionBankId(fixture.questionBank().getId());
        input.setQuestionBankName(fixture.questionBank().getName());
        input.setCourse(courseName);
        input.setAuthor(AuthorUpsertDto.builder().name(fixture.author().getName()).initials("TFA").build());

        QuestionDto saved = questionService.createQuestion(input);

        assertEquals("False", saved.getResponse1());
        assertEquals(0.0, saved.getWeightTrue());
        assertEquals(100.0, saved.getWeightFalse());
    }

    @Autowired
    TestEntityFactory testEntityFactory;

    @Test
    void compareDuplicateRecomputeAlgorithmsForIsolatedCourse() {
        String marker = UUID.randomUUID().toString();
        String courseName = "DUPLICATE-ALGORITHM-" + marker;
        TestEntityFactory.QuestionBankAuthorFixture fixture = testEntityFactory.createQuestionBankAuthorFixture(
                "Synthetic Author " + marker,
                "SA",
                "Synthetic Bank " + marker,
                courseName,
                StudyYear.Y2026_2027,
                "synthetic-duplicate-test.xlsx"
        );
        String duplicateTitle = "Synthetic duplicate title " + marker;
        String duplicateText = "Synthetic duplicate question text " + marker;
        Question firstDuplicate = testEntityFactory.createQuestion(fixture.questionBankAuthor(), QuestionType.MULTICHOICE, duplicateTitle, duplicateText);
        Question secondDuplicate = testEntityFactory.createQuestion(fixture.questionBankAuthor(), QuestionType.MULTICHOICE, duplicateTitle, duplicateText);
        Question distinctQuestion = testEntityFactory.createQuestion(
                fixture.questionBankAuthor(),
                QuestionType.MULTICHOICE,
                "Distinct title " + marker,
                "Distinct text " + marker
        );
        setDuplicateComparisonAnswers(firstDuplicate, marker);
        setDuplicateComparisonAnswers(secondDuplicate, marker);
        setDuplicateComparisonAnswers(distinctQuestion, "different-" + marker);
        questionRepository.saveAll(List.of(firstDuplicate, secondDuplicate, distinctQuestion));

        DuplicateRecomputeSummaryDto levenshteinSummary = questionDuplicationService.recomputeDuplicatesForCourseSubset(
                courseName,
                "levenshtein",
                3
        );
        DuplicateRecomputeSummaryDto jaroWinklerSummary = questionDuplicationService.recomputeDuplicatesForCourseSubset(
                courseName,
                "jaro-winkler",
                3
        );

        assertEquals(3, levenshteinSummary.totalQuestions());
        assertEquals(3, jaroWinklerSummary.totalQuestions());
        assertTrue(levenshteinSummary.duplicateErrorsCreated() > 0);
        assertTrue(jaroWinklerSummary.duplicateErrorsCreated() > 0);
    }

    private void setDuplicateComparisonAnswers(Question question, String marker) {
        question.setResponse1("Answer A " + marker);
        question.setResponse2("Answer B " + marker);
        question.setResponse3("Answer C " + marker);
        question.setResponse4("Answer D " + marker);
    }

    @Test
    void parseExcelFilesFromSyntheticFolder() throws Exception {
        String marker = UUID.randomUUID().toString();
        String courseName = "FOLDER-TEST-" + marker;
        CourseDto courseDto = courseService.createCourseIfNotExists(
                ServiceTestData.courseDtoBuilder().course(courseName)
                        .description("Synthetic folder parsing test").semester("2").universityYear("2").build()
        );
        QuestionBank questionBank = questionBankService.createQuestionBank(
                courseDto.getCourse(), "Synthetic Bank " + marker, StudyYear.Y2026_2027
        );
        Path tempDir = Files.createTempDirectory("myquiz-folder-test-");
        try {
            Path nestedDir = Files.createDirectories(tempDir.resolve("nested"));
            for (int index = 1; index <= 2; index++) {
                Path workbook = nestedDir.resolve("SyntheticAuthor-" + index + "_" + marker + ".xlsx");
                Files.write(workbook, createSyntheticMultichoiceWorkbook(marker + "-" + index));
            }

            int parsedFiles = questionService.parseExcelFilesFromFolder(questionBank, tempDir.toFile(), 0);
            assertEquals(2, parsedFiles);
            assertEquals(8, questionRepository.findAll(QuestionSpecification.byFilters(courseName, null, null, null)).size());
        } finally {
            fileService.removeDir(tempDir.toString());
        }
    }

    @Test
    void parseSingleSyntheticExcelFile() throws Exception {
        String marker = UUID.randomUUID().toString();
        String courseName = "SINGLE-FILE-TEST-" + marker;
        CourseDto courseDto = courseService.createCourseIfNotExists(
                ServiceTestData.courseDtoBuilder().course(courseName)
                        .description("Synthetic single-file parsing test").semester("2").universityYear("2").build()
        );
        QuestionBank questionBank = questionBankService.createQuestionBank(
                courseDto.getCourse(), "Synthetic Bank " + marker, StudyYear.Y2026_2027
        );
        Path tempDir = Files.createTempDirectory("myquiz-single-file-test-");
        try {
            Path workbook = tempDir.resolve("SyntheticAuthor_" + marker + ".xlsx");
            Files.write(workbook, createSyntheticMultichoiceWorkbook(marker));

            int parsedFiles = questionService.parseExcelFilesFromFolder(questionBank, workbook.toFile(), 0);
            assertEquals(1, parsedFiles);
            assertEquals(4, questionRepository.findAll(QuestionSpecification.byFilters(courseName, null, null, null)).size());
        } finally {
            fileService.removeDir(tempDir.toString());
        }
    }

    @Test
    void parseExcelFilesFromSyntheticArchive() throws Exception {
        String marker = UUID.randomUUID().toString();
        String courseName = "ARCHIVE-TEST-" + marker;
        CourseDto courseDto = courseService.createCourseIfNotExists(
                ServiceTestData.courseDtoBuilder()
                        .course(courseName)
                        .description("Synthetic archive parsing test")
                        .semester("2")
                        .universityYear("2")
                        .build()
        );
        assertNotNull(courseDto);
        QuestionBank questionBank = questionBankService.createQuestionBank(
                courseDto.getCourse(),
                "Synthetic Bank " + marker,
                StudyYear.Y2026_2027
        );
        assertNotNull(questionBank);

        Path tempDir = Files.createTempDirectory("myquiz-archive-test-");
        try {
            Path archive = tempDir.resolve("synthetic.zip");
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
                zip.putNextEntry(new ZipEntry("Synthetic_Author/questions.xlsx"));
                zip.write(createSyntheticMultichoiceWorkbook(marker));
                zip.closeEntry();
            }

            Path extractedDir = tempDir.resolve("extracted");
            Files.createDirectories(extractedDir);
            int extractedFiles = fileService.unzipAndRenameExcelFiles(archive, extractedDir);
            assertEquals(1, extractedFiles);

            int parsedFiles = questionService.parseExcelFilesFromFolder(questionBank, extractedDir.toFile(), 0);
            assertEquals(1, parsedFiles);
            assertEquals(4, questionRepository.findAll(QuestionSpecification.byFilters(courseName, null, null, null)).size());
        } finally {
            fileService.removeDir(tempDir.toString());
        }
    }

    private byte[] createSyntheticMultichoiceWorkbook(String marker) throws IOException {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Questions");
            for (int index = 0; index < 4; index++) {
                Row row = sheet.createRow(index);
                row.createCell(0).setCellValue(index + 1);
                row.createCell(1).setCellValue("Synthetic question " + marker + " " + (index + 1));
                row.createCell(2).setCellValue("Synthetic question text " + marker + " " + (index + 1));
                row.createCell(3).setCellValue(100);
                row.createCell(4).setCellValue("Correct answer " + marker + " " + index);
                row.createCell(5).setCellValue(0);
                row.createCell(6).setCellValue("Incorrect answer two " + marker + " " + index);
                row.createCell(7).setCellValue(0);
                row.createCell(8).setCellValue("Incorrect answer three " + marker + " " + index);
                row.createCell(9).setCellValue(0);
                row.createCell(10).setCellValue("Incorrect answer four " + marker + " " + index);
            }
            workbook.write(output);
            return output.toByteArray();
        }
    }

    @Test
    void getServerEncoding() {
        String result = encodingSevice.getServerEncoding();
        logger.atInfo().addArgument(result).log("Server encoding: {}");
        assertNotNull(result);
    }

    @Test
    void getQuestionsByAuthorId() {
        QuestionBankAuthor questionBankAuthor = createQuestionBankWithQuestions();
        List<Question> result = questionService.getQuestionsForAuthorId(
                questionBankAuthor.getAuthor().getId(),
                questionBankAuthor.getQuestionBank().getCourseName()
        );
        logger.atInfo().addArgument(result.size()).log("Number of questions: {}");
        result.forEach(question -> logger.atInfo().addArgument(question).log("Question: {}"));
        assertNotNull(result);
    }

    @Test
    void getQuestionsByAuthorName() {
        QuestionBankAuthor questionBankAuthor = createQuestionBankWithQuestions();
        String authorName = questionBankAuthor.getAuthor().getName();
        List<Question> result = questionService.getQuestionsForAuthorName(authorName);
        logger.atInfo().addArgument(result.size()).log("Number of questions: {}");
        result.forEach(question -> logger.atInfo().addArgument(question).log("Question: {}"));
        assertNotNull(result);
        assertTrue(result.stream().allMatch(q -> q.getQuestionBankAuthor().getAuthor().getName().contains(authorName)));
    }

    @Test
    void findQuestionByIdReturnsSavedQuestion() {
        QuestionBankAuthor questionBankAuthor = createQuestionBankWithQuestions();
        Question saved = testEntityFactory.createQuestion(
                questionBankAuthor,
                QuestionType.MULTICHOICE,
                "Lookup title",
                "Lookup text"
        );

        Question result = questionService.findQuestionById(saved.getId());

        assertNotNull(result);
        assertEquals(saved.getId(), result.getId());
        assertEquals(saved.getTitle(), result.getTitle());
    }

    @Test
    void findQuestionByIdReturnsNullForMissingQuestion() {
        assertNull(questionService.findQuestionById(-1L));
    }

    @Test
    void saveQuestionPersistsEntity() {
        QuestionBankAuthor questionBankAuthor = createQuestionBankWithQuestions();
        Question question = ServiceTestData.questionBuilder()
                                            .crtNo(9)
                                            .title("Saved title")
                                            .text("Saved text")
                                            .type(QuestionType.MULTICHOICE)
                                            .questionBankAuthor(questionBankAuthor)
                                            .build();

        Question saved = questionService.saveQuestion(question);

        assertNotNull(saved.getId());
        assertEquals("Saved title", saved.getTitle());
        assertEquals(questionBankAuthor.getId(), saved.getQuestionBankAuthor().getId());
    }

    @Test
    void deleteQuestionRemovesExistingQuestion() {
        QuestionBankAuthor questionBankAuthor = createQuestionBankWithQuestions();
        Question saved = testEntityFactory.createQuestion(
                questionBankAuthor,
                QuestionType.MULTICHOICE,
                "Delete title",
                "Delete text"
        );

        assertTrue(questionService.deleteQuestion(saved.getId()));
        assertNull(questionService.findQuestionById(saved.getId()));
    }

    @Test
    void deleteQuestionReturnsFalseForMissingQuestion() {
        assertFalse(questionService.deleteQuestion(-1L));
    }

    @Test
    void getQuestionsByQuestionBankIdReturnsOnlyMatchingQuestions() {
        QuestionBankAuthor questionBankAuthor = createQuestionBankWithQuestions();
        QuestionBankAuthor otherQuestionBankAuthor = testEntityFactory.createQuestionBankAuthorFixture(
                ServiceTestData.questionBankAuthorSpecBuilder()
                              .authorName("Other author")
                              .initials("OA")
                              .questionBankName("Other bank")
                              .course(questionBankAuthor.getQuestionBank().getCourseName())
                              .studyYear(StudyYear.Y2024_2025)
                              .source("source")
                              .build()
        ).questionBankAuthor();
        testEntityFactory.createQuestion(otherQuestionBankAuthor, QuestionType.MULTICHOICE, "Other title", "Other text");

        List<QuestionDto> result = questionService.getQuestionsByQuestionBankId(questionBankAuthor.getQuestionBank().getId());

        assertNotNull(result);
        assertTrue(result.stream().allMatch(dto -> dto.getQuestionBankId().equals(questionBankAuthor.getQuestionBank().getId())));
    }

    @Test
    void getQuestionsByQuestionBankIdReturnsEmptyListForMissingBank() {
        assertTrue(questionService.getQuestionsByQuestionBankId(-1L).isEmpty());
    }

    @Test
    void getQuestionsFilteredKeepsDeterministicOrderAcrossPages() {
        TestEntityFactory.QuestionBankAuthorFixture fixture = testEntityFactory.createQuestionBankAuthorFixture(
                ServiceTestData.questionBankAuthorSpecBuilder().build()
        );

        Question first = testEntityFactory.createQuestion(
                fixture.questionBankAuthor(), QuestionType.MULTICHOICE, "First", "First text"
        );
        first.setCrtNo(10);
        questionRepository.save(first);

        Question second = testEntityFactory.createQuestion(
                fixture.questionBankAuthor(), QuestionType.MULTICHOICE, "Second", "Second text"
        );
        second.setCrtNo(10);
        questionRepository.save(second);

        Question unnumbered = testEntityFactory.createQuestion(
                fixture.questionBankAuthor(), QuestionType.MULTICHOICE, "Unnumbered", "Unnumbered text"
        );
        unnumbered.setCrtNo(0);
        questionRepository.save(unnumbered);

        QuestionFilterResponseDto firstPage = questionService.getQuestionsFiltered(
                fixture.questionBank().getCourseName(),
                fixture.author().getId(),
                1,
                1,
                fixture.questionBank().getId(),
                null
        );
        QuestionFilterResponseDto secondPage = questionService.getQuestionsFiltered(
                fixture.questionBank().getCourseName(),
                fixture.author().getId(),
                2,
                1,
                fixture.questionBank().getId(),
                null
        );
        QuestionFilterResponseDto thirdPage = questionService.getQuestionsFiltered(
                fixture.questionBank().getCourseName(),
                fixture.author().getId(),
                3,
                1,
                fixture.questionBank().getId(),
                null
        );

        assertEquals(3L, firstPage.getTotalElements());
        assertEquals(3, firstPage.getTotalPages());
        assertEquals(List.of(first.getId()), firstPage.getQuestions().stream().map(QuestionDto::getId).toList());
        assertEquals(List.of(second.getId()), secondPage.getQuestions().stream().map(QuestionDto::getId).toList());
        assertEquals(List.of(unnumbered.getId()), thirdPage.getQuestions().stream().map(QuestionDto::getId).toList());
    }

    @Test
    void getQuestionDtosForQuestionBankAuthorRejectsNullId() {
        assertThrows(IllegalArgumentException.class, () -> questionService.getQuestionDtosForQuestionBankAuthor(null));
    }

    @Test
    void getQuestionDtosForQuestionBankAuthorReturnsDtos() {
        QuestionBankAuthor questionBankAuthor = createQuestionBankWithQuestions();

        List<QuestionDto> result = questionService.getQuestionDtosForQuestionBankAuthor(questionBankAuthor.getId());

        assertNotNull(result);
        assertTrue(result.size() >= 2);
    }

    @Test
    void getQuestionBankQuestionsForAuthorReturnsQuestions() {
        QuestionBankAuthor questionBankAuthor = createQuestionBankWithQuestions();

        List<Question> result = questionService.getQuestionBankQuestionsForAuthor(questionBankAuthor.getId());

        assertNotNull(result);
        assertTrue(result.size() >= 2);
        assertTrue(result.stream().allMatch(q -> q.getQuestionBankAuthor().getId().equals(questionBankAuthor.getId())));
    }

    @Test
    void getQuestionBankQuestionsForAuthorReturnsEmptyListForMissingAuthor() {
        assertTrue(questionService.getQuestionBankQuestionsForAuthor(-1L).isEmpty());
    }

    private QuestionBankAuthor createQuestionBankWithQuestions() {
        TestEntityFactory.QuestionBankAuthorFixture fixture = testEntityFactory.createQuestionBankAuthorFixture(ServiceTestData.questionBankAuthorSpecBuilder().build());
        QuestionBankAuthor questionBankAuthor = fixture.questionBankAuthor();

        Question question1 = ServiceTestData.questionBuilder().crtNo(1).title(ServiceTestData.AUTHOR_QUESTION_1_TITLE).text(ServiceTestData.AUTHOR_QUESTION_1_TEXT)
                                                    .type(QuestionType.MULTICHOICE).questionBankAuthor(questionBankAuthor).build();

        Question question2 = ServiceTestData.questionBuilder().crtNo(2).title(ServiceTestData.AUTHOR_QUESTION_2_TITLE).text(ServiceTestData.AUTHOR_QUESTION_2_TEXT)
                                                    .type(QuestionType.MULTICHOICE).questionBankAuthor(questionBankAuthor).build();

        List<Question> questions = List.of(
                questionRepository.save(question1),
                questionRepository.save(question2)
        );
        questionBankAuthor.setQuestions(questions);

        logger.atInfo().addArgument(fixture.author()).log("Author: {}");
        return questionBankAuthor;
    }

}
