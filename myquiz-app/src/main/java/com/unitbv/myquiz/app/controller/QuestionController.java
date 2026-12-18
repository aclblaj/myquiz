package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.api.dto.AuthorDto;
import com.unitbv.myquiz.api.dto.AuthorSummaryDto;
import com.unitbv.myquiz.api.dto.CourseOptionDto;
import com.unitbv.myquiz.api.dto.DuplicateUnlinkRequestDto;
import com.unitbv.myquiz.api.dto.QuestionBankDto;
import com.unitbv.myquiz.api.dto.QuestionCorrectionDto;
import com.unitbv.myquiz.api.dto.QuestionDto;
import com.unitbv.myquiz.api.dto.QuestionFilterRequestDto;
import com.unitbv.myquiz.api.dto.QuestionFilterResponseDto;
import com.unitbv.myquiz.api.dto.QuestionUpsertDto;
import com.unitbv.myquiz.api.interfaces.QuestionApi;
import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.api.types.QuestionType;
import com.unitbv.myquiz.api.util.PaginationParams;
import com.unitbv.myquiz.api.util.PaginationSupport;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.app.entities.QuestionBankAuthor;
import com.unitbv.myquiz.app.services.author.AuthorService;
import com.unitbv.myquiz.app.services.course.CourseService;
import com.unitbv.myquiz.app.services.filter.FilterOptionsService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankAuthorService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankService;
import com.unitbv.myquiz.app.services.question.QuestionCorrectionService;
import com.unitbv.myquiz.app.services.question.QuestionService;
import com.unitbv.myquiz.app.services.duplicate.DuplicateUnlinkResult;
import com.unitbv.myquiz.app.exception.ApiException;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/questions")
public class QuestionController implements QuestionApi {

    // Use SLF4J's log.info for consistency and compatibility
    private static final Logger log = LoggerFactory.getLogger(QuestionController.class);
    private static final String SAMPLE_CHAPTER = "Databases";
    public static final String QUESTION_NOT_FOUND = "Question not found: {}";
    // Use constructor injection for all dependencies
    private final QuestionService questionService;
    private final AuthorService authorService;
    private final CourseService courseService;
    private final QuestionBankService questionBankService;
    private final QuestionBankAuthorService questionBankAuthorService;
    private final QuestionCorrectionService questionCorrectionService;
    private final FilterOptionsService filterOptionsService;

    public QuestionController(
            QuestionService questionService, AuthorService authorService, CourseService courseService, QuestionBankService questionBankService, QuestionBankAuthorService questionBankAuthorService,
            QuestionCorrectionService questionCorrectionService, FilterOptionsService filterOptionsService
    ) {
        this.questionService = questionService;
        this.authorService = authorService;
        this.courseService = courseService;
        this.questionBankService = questionBankService;
        this.questionBankAuthorService = questionBankAuthorService;
        this.questionCorrectionService = questionCorrectionService;
        this.filterOptionsService = filterOptionsService;
    }

    @Override
    public ResponseEntity<List<QuestionDto>> getAllQuestions() {
        log.atInfo().log("Getting all questions");
        List<QuestionDto> questions = questionService.getAllQuestions();
        return ResponseEntity.ok(questions != null ? questions : new ArrayList<>());
    }

    @Override
    public ResponseEntity<QuestionDto> getQuestionById(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        log.atInfo().addArgument(id).log("Getting question by id: {}");
        QuestionDto question = questionService.getQuestionById(id);
        if (question == null) {
            throw new ResourceNotFoundException(ApiErrorCode.QUESTION_NOT_FOUND, "question id=" + id);
        }
        return ResponseEntity.ok(question);
    }

    @Override
    public ResponseEntity<QuestionDto> createQuestion(@Valid @RequestBody QuestionUpsertDto questionDto) {
        log.atInfo().log("Creating new question");
        if (questionDto == null) {
            throw new InvalidRequestException("question payload is required");
        }
        QuestionDto createdQuestion = questionService.createQuestion(questionDto);
        if (createdQuestion == null) {
            throw new ApiException(ApiErrorCode.INTERNAL_ERROR, "Question service returned null after create");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(createdQuestion);
    }

    @Override
    public ResponseEntity<QuestionDto> updateQuestion(@PathVariable(ControllerSettings.PATH_ID) Long id, @Valid @RequestBody QuestionUpsertDto questionDto) {
        log.atInfo().addArgument(id).log("Updating question with id: {}");
        if (questionDto == null) {
            throw new InvalidRequestException("question payload is required for id=" + id);
        }
        QuestionDto updatedQuestion = questionService.updateQuestion(id, questionDto);
        if (updatedQuestion == null) {
            throw new ResourceNotFoundException(ApiErrorCode.QUESTION_NOT_FOUND, "question id=" + id);
        }
        return ResponseEntity.ok(updatedQuestion);
    }

    @Override
    public ResponseEntity<Void> deleteQuestion(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        log.atInfo().addArgument(id).log("Deleting question with id: {}");
        if (!questionService.deleteQuestion(id)) {
            throw new ResourceNotFoundException(ApiErrorCode.QUESTION_NOT_FOUND, "question id=" + id);
        }
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<QuestionFilterResponseDto> getQuestionsByQuestionBankId(@PathVariable(ControllerSettings.PATH_QUESTION_BANK_ID) Long questionBankId) {
        log.atInfo().addArgument(questionBankId).log("Getting questions by questionBank id: {}");
        QuestionBankDto questionBankById = questionBankService.getQuestionBankById(questionBankId);
        if (questionBankById == null) {
            throw new ResourceNotFoundException(ApiErrorCode.QUESTION_BANK_NOT_FOUND, "questionBank id=" + questionBankId);
        }
        return ResponseEntity.ok(buildQuestionFilterResponse(
                questionBankById,
                questionBankId,
                null,
                questionService.getQuestionsByQuestionBankId(questionBankId)
        ));
    }

    @Override
    public ResponseEntity<QuestionFilterResponseDto> listQuestionsFiltered(@Valid @RequestBody QuestionFilterRequestDto filterInput) {
        log.atInfo().addArgument(filterInput).log("Filtering questions with input: {}");

        // Validate and normalize input
        if (filterInput == null) {
            throw new InvalidRequestException("question filter payload is required");
        }

        Long questionBankId = filterInput.getQuestionBankId();
        AuthorSummaryDto authorInfo = resolveAuthorInfo(filterInput.getAuthorId());
        String selectedCourse = null;
        Long selectedCourseId = filterInput.getCourseId();
        if (selectedCourseId != null) {
            selectedCourse = courseService.getCourseName(selectedCourseId);
            if (selectedCourse == null || selectedCourse.isBlank()) {
                throw new ResourceNotFoundException(ApiErrorCode.COURSE_NOT_FOUND, "course id=" + selectedCourseId);
            }
        } else if (filterInput.getCourse() != null) {
            selectedCourse = filterInput.getCourse().trim();
        }
        if (selectedCourse != null && selectedCourse.isEmpty()) {
            selectedCourse = null;
        }
        if (selectedCourse == null && questionBankId != null) {
            QuestionBankDto selectedQuestionBank = questionBankService.getQuestionBankById(questionBankId);
            if (selectedQuestionBank == null) {
                throw new ResourceNotFoundException(ApiErrorCode.QUESTION_BANK_NOT_FOUND, "questionBank id=" + questionBankId);
            }
            selectedCourse = selectedQuestionBank.getCourse();
            selectedCourseId = selectedQuestionBank.getCourseId();
        }

        PaginationParams pagination = PaginationSupport.normalize(filterInput.getPage(), filterInput.getPageSize());
        int validPage = pagination.page();
        int validPageSize = pagination.pageSize();

        QuestionFilterResponseDto filteredQuestions = questionService.getQuestionsFiltered(
                selectedCourse,
                authorInfo.getId(),
                validPage,
                validPageSize,
                questionBankId,
                filterInput.getQuestionType()
        );

        // Enrich response with resolved author information (name resolved from ID)
        filteredQuestions.setAuthorName(authorInfo.getName());
        filteredQuestions.setSelectedCourseId(selectedCourseId);
        filteredQuestions.setAuthors(filterOptionsService.resolveAuthorOptions(questionBankId, selectedCourse));

        return ResponseEntity.ok(filteredQuestions);
    }

    /**
     * Get duplicates for a specific question.
     * Returns the question and all its related duplicates.
     *
     * @param id The question ID
     * @return Question DTO enriched with duplicates
     */
    @Override
    public ResponseEntity<QuestionDto> getQuestionDuplicates(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        log.atInfo().addArgument(id).log("Getting duplicates for question {}");
        QuestionDto questionWithDuplicates = questionService.getQuestionWithDuplicates(id);
        if (questionWithDuplicates == null) {
            throw new ResourceNotFoundException(ApiErrorCode.QUESTION_NOT_FOUND, "question id=" + id);
        }
        return ResponseEntity.ok(questionWithDuplicates);
    }

    /**
     * Remove specific duplication links for a question.
     * This keeps both questions intact but removes the duplication association.
     *
     * @param id           The primary question ID
     * @param selectionDto Contains list of duplicate IDs to unlink
     * @return Success response
     */
    @Override
    public ResponseEntity<Void> removeQuestionDuplicates(@PathVariable(ControllerSettings.PATH_ID) Long id, @Valid @RequestBody DuplicateUnlinkRequestDto selectionDto) {
        log.atInfo().addArgument(id).log("Removing duplication links for question {}");
        if (selectionDto == null || selectionDto.getDuplicateQuestionIds() == null || selectionDto.getDuplicateQuestionIds().isEmpty()) {
            throw new InvalidRequestException("duplicate question selection is required");
        }

        DuplicateUnlinkResult result = questionService.removeDuplicationLinks(
                id,
                selectionDto.getDuplicateQuestionIds()
        );

        if (result.status() == DuplicateUnlinkResult.Status.QUESTION_NOT_FOUND) {
            throw new ResourceNotFoundException(ApiErrorCode.QUESTION_NOT_FOUND, "question id=" + id);
        }
        log.atInfo().addArgument(id).addArgument(result.removedLinks()).log("Removed {} duplication links for question {}");
        return ResponseEntity.noContent().build();
    }

    /**
     * Remove all duplication links for a question, regardless of pagination.
     *
     * @param id The primary question ID
     * @return Success response
     */
    @Override
    public ResponseEntity<Void> removeAllQuestionDuplicates(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        log.atInfo().addArgument(id).log("Removing all duplication links for question {}");
        DuplicateUnlinkResult result = questionService.removeAllDuplicationLinks(id);

        if (result.status() == DuplicateUnlinkResult.Status.QUESTION_NOT_FOUND) {
            throw new ResourceNotFoundException(ApiErrorCode.QUESTION_NOT_FOUND, "question id=" + id);
        }
        log.atInfo().addArgument(id).addArgument(result.removedLinks()).log("Removed {} duplication links for question {}");
        return ResponseEntity.noContent().build();
    }

    /**
     * Delete a question that is marked as a duplicate.
     * This completely removes the question and all its associations.
     *
     * @param id The question ID to delete
     * @return Success response
     */
    @Override
    public ResponseEntity<Void> deleteDuplicateQuestion(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        log.atInfo().addArgument(id).log("Deleting duplicate question {}");
        if (!questionService.removeDuplicateQuestion(id)) {
            throw new ResourceNotFoundException(ApiErrorCode.QUESTION_NOT_FOUND, "question id=" + id);
        }
        log.atInfo().addArgument(id).log("Successfully deleted duplicate question {}");
        return ResponseEntity.noContent().build();
    }

    /**
     * Get all questions with duplicates in a specified course.
     * Returns a filtered list showing only questions that have duplication errors.
     *
     * @param course The course name
     * @return List of questions with duplicates
     */
    @Override
    public ResponseEntity<Map<String, Object>> getQuestionsWithDuplicatesInCourse(@PathVariable(ControllerSettings.PATH_COURSE) String course) {
        log.atInfo().addArgument(course).log("Getting questions with duplicates in course {}");
        if (course == null || course.trim().isEmpty()) {
            throw new InvalidRequestException("course name is required");
        }

        List<QuestionDto> duplicates = questionService.getQuestionsWithDuplicates(course);

        Map<String, Object> response = new HashMap<>();
        response.put(ControllerSettings.RESPONSE_KEY_STATUS, ControllerSettings.KEY_SUCCESS);
        response.put("course", course);
        response.put("duplicateCount", duplicates != null ? duplicates.size() : 0);
        response.put("questions", duplicates != null ? duplicates : new ArrayList<>());

        log.atInfo().addArgument(course).addArgument(duplicates != null ? duplicates.size() : 0).log("Found {} questions with duplicates in course {}");

        return ResponseEntity.ok(response);
    }

    @Override
    public ResponseEntity<QuestionCorrectionDto> correctGrammar(@PathVariable(ControllerSettings.PATH_ID) Long id, @Valid @RequestBody QuestionCorrectionDto correctionDto) {
        if (correctionDto == null || correctionDto.getOriginalQuestion() == null) {
            throw new InvalidRequestException("Correction payload is required");
        }
        log.atInfo().addArgument(id).log("[APP] Processing grammar correction for question {}");
        return ResponseEntity.ok(questionCorrectionService.correctGrammar(correctionDto));
    }

    @Override
    public ResponseEntity<QuestionCorrectionDto> improveQuestion(@PathVariable(ControllerSettings.PATH_ID) Long id, @Valid @RequestBody QuestionCorrectionDto correctionDto) {
        if (correctionDto == null || correctionDto.getOriginalQuestion() == null) {
            throw new InvalidRequestException("Correction payload is required");
        }
        log.atInfo().addArgument(id).log("[APP] Processing question improvement for question {}");
        return ResponseEntity.ok(questionCorrectionService.improveQuestion(correctionDto));
    }

    @Override
    public ResponseEntity<Map<String, String>> generateAlternatives(@PathVariable(ControllerSettings.PATH_ID) Long id, @Valid @RequestBody QuestionCorrectionDto correctionDto) {
        if (correctionDto == null || correctionDto.getOriginalQuestion() == null) {
            throw new InvalidRequestException("Correction payload is required");
        }
        log.atInfo().addArgument(id).log("[APP] Processing generate alternatives for question {}");
        String alternatives = questionCorrectionService.generateAlternatives(correctionDto);
        Map<String, String> response = new HashMap<>();
        response.put("alternatives", alternatives);
        response.put(ControllerSettings.RESPONSE_KEY_STATUS, ControllerSettings.KEY_SUCCESS);
        return ResponseEntity.ok(response);
    }

    @Override
    public ResponseEntity<Map<String, String>> explainAnswer(@PathVariable(ControllerSettings.PATH_ID) Long id, @Valid @RequestBody QuestionCorrectionDto correctionDto) {
        log.atInfo().addArgument(id).log("[APP] Processing explain answer for question {}");
        if (correctionDto == null || correctionDto.getOriginalQuestion() == null) {
            throw new InvalidRequestException("Correction payload is required");
        }
        String explanation = questionCorrectionService.explainAnswer(correctionDto);
        Map<String, String> response = new HashMap<>();
        response.put("explanation", explanation);
        response.put(ControllerSettings.RESPONSE_KEY_STATUS, ControllerSettings.KEY_SUCCESS);
        return ResponseEntity.ok(response);
    }

    /**
     * Resolves author information from a numeric author ID.
     */
    private AuthorSummaryDto resolveAuthorInfo(Long authorId) {
        if (authorId == null) {
            return new AuthorSummaryDto(
                    null,
                    "",
                    null
            );
        }

        AuthorDto author = authorService.getAuthorById(authorId);
        String authorName = author != null ? author.getName() : "";
        String authorInitials = author != null ? author.getInitials() : null;
        return new AuthorSummaryDto(
                authorId,
                authorName,
                authorInitials
        );
    }


    @Override
    public ResponseEntity<QuestionFilterResponseDto> getQuestionsByAuthorAndQuestionBank(
            @PathVariable(ControllerSettings.PATH_AUTHOR_ID) Long authorId,
            @PathVariable(ControllerSettings.PATH_QUESTION_BANK_ID) Long questionBankId
    ) {
        log.atInfo().addArgument(authorId).addArgument(questionBankId).log("Getting questions by author {} and questionBank {}");
        var qaOpt = questionBankAuthorService.getQuestionBankAuthorByQuestionBankIdAndAuthorId(
                questionBankId,
                authorId
        );
        if (qaOpt.isEmpty()) {
            throw new ResourceNotFoundException(ApiErrorCode.RESOURCE_NOT_FOUND,
                    "questionBankAuthor authorId=" + authorId + ", questionBankId=" + questionBankId);
        }
        QuestionBankAuthor questionBankAuthor = qaOpt.get();
        QuestionBankDto questionBankDto = questionBankService.getQuestionBankById(questionBankId);
        if (questionBankDto == null) {
            throw new ResourceNotFoundException(ApiErrorCode.QUESTION_BANK_NOT_FOUND, "questionBank id=" + questionBankId);
        }
        return ResponseEntity.ok(buildQuestionFilterResponse(
                questionBankDto,
                questionBankId,
                authorId,
                questionService.getQuestionDtosForQuestionBankAuthor(questionBankAuthor.getId())
        ));
    }

    /**
     * Returns a sample question populated with demo data for the given type.
     * Used by the question editors to fill in example values.
     *
     * @param type question type: MULTICHOICE or TRUEFALSE
     * @return QuestionDto pre-filled with sample data
     */
    @Override
    public ResponseEntity<QuestionDto> getSampleQuestion(@org.springframework.web.bind.annotation.RequestParam(value = "type", defaultValue = "MULTICHOICE") String type) {
        try {
            QuestionType qType = QuestionType.valueOf(type.toUpperCase());
            return ResponseEntity.ok(buildSampleQuestion(qType));
        }
        catch (IllegalArgumentException e) {
            log.atWarn().addArgument(type).log("Invalid question type for sample: {}");
            throw new InvalidRequestException("unsupported question sample type: " + type, e);
        }
    }

    private QuestionFilterResponseDto buildQuestionFilterResponse(QuestionBankDto questionBankDto, Long questionBankId, Long selectedAuthorId, List<QuestionDto> questions) {
        QuestionFilterResponseDto dto = QuestionFilterResponseDto.builder().questions(questions != null ? questions : new ArrayList<>()).selectedQuestionBank(questionBankDto)
                                                                 .selectedCourse(questionBankDto.getCourse()).selectedCourseId(questionBankDto.getCourseId()).selectedAuthorId(selectedAuthorId)
                                                                 .selectedQuestionBankId(questionBankId).build();
        dto.setAuthors(resolveAuthorsForCourse(questionBankDto.getCourse()));
        dto.setAllCourses(getAllCourseInfos());
        return dto;
    }

    private List<AuthorSummaryDto> resolveAuthorsForCourse(String course) {
        List<AuthorSummaryDto> authors = course != null ? authorService.getAuthorsByCourse(course) : authorService.getAllAuthorsBasic();
        return authors != null ? authors : new ArrayList<>();
    }

    private List<CourseOptionDto> getAllCourseInfos() {
        List<CourseOptionDto> courses = courseService.getAllCourses().stream().map(CourseOptionDto::from).filter(java.util.Objects::nonNull).toList();
        return courses != null ? courses : new ArrayList<>();
    }

    private QuestionDto buildSampleQuestion(QuestionType qType) {
        QuestionDto sample = new QuestionDto();
        sample.setType(qType);
        sample.setAuthor(AuthorSummaryDto.builder().name(ControllerSettings.DEFAULT_AUTHOR).initials(authorService.extractInitials(ControllerSettings.DEFAULT_AUTHOR)).build());
        sample.setCourse(ControllerSettings.DEFAULT_COURSE);
        sample.setQuestionBankName(ControllerSettings.DEFAULT_QUESTION_BANK);
        if (qType == QuestionType.MULTICHOICE) {
            populateMultichoiceSample(sample);
        } else {
            populateTrueFalseSample(sample);
        }
        return sample;
    }

    private void populateMultichoiceSample(QuestionDto sample) {
        sample.setTitle("SQL Query Basics");
        sample.setText("Which SQL statement is used to retrieve data from a database table?");
        sample.setChapter(SAMPLE_CHAPTER);
        sample.setResponse1("SELECT");
        sample.setResponse2("INSERT");
        sample.setResponse3("UPDATE");
        sample.setResponse4("DELETE");
        sample.setWeightResponse1(100.0);
        sample.setWeightResponse2(-100.0);
        sample.setWeightResponse3(-100.0);
        sample.setWeightResponse4(-100.0);
    }

    private void populateTrueFalseSample(QuestionDto sample) {
        sample.setTitle("SQL Statement Usage");
        sample.setText("The SQL statement SELECT is used to retrieve data from a table.");
        sample.setChapter(SAMPLE_CHAPTER);
        sample.setResponse1("True");
        sample.setWeightTrue(100.0);
        sample.setWeightFalse(0.0);
    }
}
