package com.unitbv.myquiz.app.services.question;

import com.unitbv.myquiz.app.services.duplicate.DuplicateUnlinkResult;
import com.unitbv.myquiz.app.services.duplicate.QuestionDuplicateLinkService;
import com.unitbv.myquiz.app.services.filter.FilterOptionsService;
import com.unitbv.myquiz.app.services.importing.ExcelParsingService;

import com.unitbv.myquiz.api.dto.QuestionDto;
import com.unitbv.myquiz.api.dto.QuestionUpsertDto;
import com.unitbv.myquiz.api.dto.QuestionFilterResponseDto;
import com.unitbv.myquiz.api.types.QuestionType;
import com.unitbv.myquiz.api.util.PaginationParams;
import com.unitbv.myquiz.api.util.PaginationSupport;
import com.unitbv.myquiz.app.entities.Author;
import com.unitbv.myquiz.app.entities.Question;
import com.unitbv.myquiz.app.exception.ApiException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.app.entities.QuestionBank;
import com.unitbv.myquiz.app.mapper.QuestionDtoEnricher;
import com.unitbv.myquiz.app.mapper.QuestionMapper;
import com.unitbv.myquiz.app.repositories.QuestionRepository;
import com.unitbv.myquiz.app.specifications.QuestionSpecification;
import com.unitbv.myquiz.app.util.QuestionOrdering;
import com.unitbv.myquiz.app.util.SpringDataPaginationAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

@Service
public class QuestionService {

    private static final Logger logger = LoggerFactory.getLogger(QuestionService.class);
    private static final String EXCEL_FILE_EXTENSION = ".xlsx";
    private final QuestionRepository questionRepository;
    private final QuestionMapper questionMapper;
    private final QuestionDtoEnricher questionDtoEnricher;
    private final ExcelParsingService excelParsingService;
    private final QuestionDuplicateLinkService questionDuplicateLinkService;
    private final QuestionAssignmentService questionAssignmentService;
    private final TextProcessingService textProcessingService;
    private final FilterOptionsService filterOptionsService;

    @Autowired
    public QuestionService(
            QuestionRepository questionRepository,
            QuestionMapper questionMapper, QuestionDtoEnricher questionDtoEnricher, ExcelParsingService excelParsingService,
            QuestionDuplicateLinkService questionDuplicateLinkService, QuestionAssignmentService questionAssignmentService,
            TextProcessingService textProcessingService, FilterOptionsService filterOptionsService
    ) {
        this.questionRepository = questionRepository;
        this.questionMapper = questionMapper;
        this.questionDtoEnricher = questionDtoEnricher;
        this.excelParsingService = excelParsingService;
        this.questionDuplicateLinkService = questionDuplicateLinkService;
        this.questionAssignmentService = questionAssignmentService;
        this.textProcessingService = textProcessingService;
        this.filterOptionsService = filterOptionsService;
    }

    /**
     * Recursively parse Excel files from a folder structure.
     * <p>
     * This method traverses a directory tree, processing Excel files (.xlsx) and tracking invalid files.
     * It follows the upload-sd.md specifications for archive upload (Section 2.4).
     * <p>
     * Directory Structure Expected:
     * - Root folder containing author subfolders or direct Excel files
     * - Each author subfolder contains Excel files submitted by that author
     * - File names are used to extract author information
     *
     * @param questionBank The questionBank to associate questions with
     * @param folder       The root folder or file to process
     * @param noFilesInput Starting count of processed files
     * @return Total number of Excel files successfully processed
     * @throws IllegalArgumentException if questionBank is null
     */
    public int parseExcelFilesFromFolder(QuestionBank questionBank, File folder, int noFilesInput) {
        // Delegate to ExcelParsingService (convert File to Path)
        return excelParsingService.parseExcelFilesFromFolder(
                questionBank,
                folder.toPath(),
                noFilesInput
        );
    }

    /**
     * Parse an Excel file and extract questions from all sheets.
     * <p>
     * Processes the first sheet as multichoice questions and optionally
     * the second sheet as true/false questions. Creates a QuestionBankAuthor
     * association and tracks all errors during parsing.
     * <p>
     * Additionally checks for duplicate questions within the same course
     * and creates duplication associations if found.
     *
     * @param questionBank The questionBank to associate questions with (must not be null)
     * @param author       The author who submitted the file (must not be null)
     * @param filePath     Path to the Excel file (.xlsx format)
     * @return Status message indicating success or error details
     * @throws IllegalArgumentException if questionBank or author is null
     */
    public String parseFileSheets(QuestionBank questionBank, Author author, String filePath) {
        // Input validation
        if (questionBank == null) {
            throw new IllegalArgumentException("QuestionBank cannot be null");
        }
        if (author == null) {
            throw new IllegalArgumentException("Author cannot be null");
        }
        if (filePath == null || filePath.trim().isEmpty()) {
            throw new IllegalArgumentException("File path cannot be null or empty");
        }

        File file = new File(filePath);
        if (!file.exists()) {
            logger.atError().addArgument(filePath).log("File does not exist: {}");
            return "Error: File does not exist";
        }
        if (!file.canRead()) {
            logger.atError().addArgument(filePath).log("File is not readable: {}");
            return "Error: File is not readable";
        }
        if (!filePath.toLowerCase().endsWith(EXCEL_FILE_EXTENSION)) {
            logger.atError().addArgument(filePath).log("Invalid file type: {}");
            return "Error: Only .xlsx files are supported";
        }

        // Delegate parsing flow to the dedicated parser service.
        return excelParsingService.parseFileSheets(
                questionBank,
                author,
                file.toPath()
        );
    }

    @CacheEvict(value = {
            "questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"
    }, allEntries = true)
    public Question saveQuestion(Question question) {
        return questionRepository.save(question);
    }

    public Question findQuestionById(Long id) {
        return questionRepository.findOne(QuestionSpecification.byId(id)).orElse(null);
    }

    @CacheEvict(
            value = {
                    "questions",
                    "allQuestions",
                    "questionsByQuestionBank",
                    "questionsByAuthor",
                    "questionsByAuthorName"
            }, allEntries = true
    )
    @Transactional
    public boolean deleteQuestion(Long id) {
        return deleteQuestionInternal(id);
    }

    private boolean deleteQuestionInternal(Long id) {
        Question question = findQuestionById(id);
        if (question != null) {
            questionDuplicateLinkService.removeAllDuplicateAssociationsForQuestion(id);
            questionRepository.deleteById(id);
            return true;
        }
        return false;
    }

    public List<Question> findAllQuestions() {
        return ((List<Question>) questionRepository.findAll()).stream()
                .sorted(QuestionOrdering.byCrtNoThenId())
                .toList();
    }

    public List<Question> getQuestionBankQuestionsForAuthor(Long id) {
        Specification<Question> spec = QuestionSpecification.byQuestionBankAuthorId(id);
        return questionRepository.findAll(spec).stream()
                .sorted(QuestionOrdering.byCrtNoThenId())
                .toList();
    }

    @Transactional(readOnly = true)
    public List<QuestionDto> getQuestionDtosForQuestionBankAuthor(Long questionBankAuthorId) {
        if (questionBankAuthorId == null) {
            throw new IllegalArgumentException("QuestionBankAuthor ID cannot be null");
        }

        return convertQuestionsToEnrichedDtos(getQuestionBankQuestionsForAuthor(questionBankAuthorId));
    }

    public List<Question> getQuestionsForAuthorId(Long authorId, String course) {
        Specification<Question> spec = QuestionSpecification.byFilters(
                course,
                authorId,
                null,
                null
        );
        return questionRepository.findAll(spec).stream()
                .sorted(QuestionOrdering.byCrtNoThenId())
                .toList();
    }

    public List<Question> getQuestionsForAuthorName(String authorName) {
        Specification<Question> spec = QuestionSpecification.hasAuthorName(authorName);
        return questionRepository.findAll(spec).stream()
                .sorted(QuestionOrdering.byCrtNoThenId())
                .toList();
    }

    @Cacheable(value = "questionsByQuestionBank", key = "#questionBankId")
    @Transactional(readOnly = true)
    public List<QuestionDto> getQuestionsByQuestionBankId(Long questionBankId) {
        Specification<Question> spec = QuestionSpecification.byFilters(
                null,
                null,
                questionBankId,
                null
        );
        List<Question> questions = questionRepository.findAll(spec).stream()
                .sorted(QuestionOrdering.byCrtNoThenId())
                .toList();
        return convertQuestionsToEnrichedDtos(questions);
    }

    /**
     * Helper method to convert Question entities to DTOs with error enrichment.
     * Consolidates the repeated pattern of mapping to DTO and enriching with errors.
     *
     * @param questions Questions to convert
     * @return Converted and enriched DTOs
     */
    private List<QuestionDto> convertQuestionsToEnrichedDtos(List<Question> questions) {
        if (questions == null || questions.isEmpty()) {
            return List.of();
        }
        List<QuestionDto> dtos = questions.stream().map(questionMapper::toDto).toList();
        questionDtoEnricher.enrichListWithErrors(
                dtos,
                questions
        );
        return dtos;
    }

    @Cacheable(value = "allQuestions")
    @Transactional(readOnly = true)
    public List<QuestionDto> getAllQuestions() {
        return convertQuestionsToEnrichedDtos(findAllQuestions());
    }

    // REST API operation implementations

    @Cacheable(value = "questions", key = "#id")
    @Transactional(readOnly = true)
    public QuestionDto getQuestionById(Long id) {
        Question question = findQuestionById(id);
        return question != null ? createEnrichedDto(question) : null;
    }

    @CacheEvict(
            value = {
                    "questions",
                    "allQuestions",
                    "questionsByQuestionBank",
                    "questionsByAuthor",
                    "questionsByAuthorName",
                    "allQuestionBankInfo",
                    "questionBankInfoByCourse"
            }, allEntries = true
    )
    @Transactional
    public QuestionDto createQuestion(QuestionUpsertDto questionDto) {
        Question question = questionMapper.toEntity(questionDto);
        deriveTrueFalseWeights(question);
        question.setAnswerReferenceText(textProcessingService.sanitizeReferenceForSave(questionDto.getAnswerReferenceText()));

        questionAssignmentService.assignQuestionBankAuthor(
                questionDto,
                question,
                null
        );

        Question savedQuestion = saveQuestion(question);
        return questionMapper.toDto(savedQuestion);
    }

    @CacheEvict(
            value = {
                    "questions",
                    "allQuestions",
                    "questionsByQuestionBank",
                    "questionsByAuthor",
                    "questionsByAuthorName",
                    "allQuestionBankInfo",
                    "questionBankInfoByCourse"
            }, allEntries = true
    )
    @Transactional
    public QuestionDto updateQuestion(Long id, QuestionUpsertDto questionDto) {
        if (id == null || questionDto == null) {
            return null;
        }
        Question existingQuestion = findQuestionById(id);
        if (existingQuestion == null) {
            return null;
        }

        applyEditableFields(
                existingQuestion,
                questionDto
        );
        questionAssignmentService.assignQuestionBankAuthor(
                questionDto,
                existingQuestion,
                existingQuestion.getQuestionBankAuthor()
        );

        Question savedQuestion = saveQuestion(existingQuestion);
        return questionMapper.toDto(savedQuestion);
    }

    private void applyEditableFields(Question existingQuestion, QuestionUpsertDto questionDto) {
        existingQuestion.setTitle(questionDto.getTitle());
        existingQuestion.setText(questionDto.getText());
        existingQuestion.setAnswerReferenceText(textProcessingService.sanitizeReferenceForSave(questionDto.getAnswerReferenceText()));
        existingQuestion.setChapter(questionDto.getChapter());
        if (questionDto.getType() != null) {
            existingQuestion.setType(questionDto.getType());
        }
        if (questionDto.getRow() != null) {
            existingQuestion.setCrtNo(questionDto.getRow());
        }

        existingQuestion.setResponse1(questionDto.getResponse1());
        existingQuestion.setResponse2(questionDto.getResponse2());
        existingQuestion.setResponse3(questionDto.getResponse3());
        existingQuestion.setResponse4(questionDto.getResponse4());
        existingQuestion.setWeightResponse1(questionDto.getWeightResponse1());
        existingQuestion.setWeightResponse2(questionDto.getWeightResponse2());
        existingQuestion.setWeightResponse3(questionDto.getWeightResponse3());
        existingQuestion.setWeightResponse4(questionDto.getWeightResponse4());
        deriveTrueFalseWeights(existingQuestion);
    }

    private static void deriveTrueFalseWeights(Question question) {
        if (question.getType() != QuestionType.TRUEFALSE) {
            question.setWeightTrue(null);
            question.setWeightFalse(null);
            return;
        }
        if (question.getResponse1() == null) return;

        String answer = question.getResponse1().trim();
        if ("true".equalsIgnoreCase(answer)) {
            question.setResponse1("True");
            question.setWeightTrue(100.0);
            question.setWeightFalse(0.0);
        } else if ("false".equalsIgnoreCase(answer)) {
            question.setResponse1("False");
            question.setWeightTrue(0.0);
            question.setWeightFalse(100.0);
        }
    }

    @Transactional(readOnly = true)
    public QuestionFilterResponseDto getQuestionsFiltered(String course, Long authorId, Integer page, Integer pageSize, Long questionBankId, QuestionType questionType) {
        String normalizedCourse = (course != null && !course.trim().isEmpty()) ? course.trim() : null;

        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        int validPage = pagination.page();
        int validPageSize = pagination.pageSize();

        Pageable pageable = SpringDataPaginationAdapter.toPageable(pagination, "crtNo", "asc", "id");
        Specification<Question> spec = QuestionSpecification.byFilters(
                normalizedCourse,
                authorId,
                questionBankId,
                questionType
        );

        long startTime = System.currentTimeMillis();
        Page<Question> questions = questionRepository.findAll(
                spec,
                pageable
        );
        if (questions.getTotalPages() > 0 && validPage > questions.getTotalPages()) {
            validPage = questions.getTotalPages();
            pageable = SpringDataPaginationAdapter.toPageable(validPage, validPageSize, "crtNo", "asc", "id");
            questions = questionRepository.findAll(spec, pageable);
        }
        long queryTime = System.currentTimeMillis() - startTime;

        logger.atInfo().log(
                "Fetched page {} ({} questions of {} total) in {}ms for filters: course='{}', authorId={}, questionBankId={}, type={}",
                validPage,
                questions.getNumberOfElements(),
                questions.getTotalElements(),
                queryTime,
                normalizedCourse,
                authorId,
                questionBankId,
                questionType
        );

        List<QuestionDto> questionDtos = convertQuestionsToEnrichedDtos(questions.getContent());
        QuestionFilterResponseDto dto = QuestionFilterResponseDto.builder()
                .questions(questionDtos)
                // Return 1-based page number for frontend
                .page(questions.getNumber() + 1)
                .pageSize(validPageSize)
                .totalPages(questions.getTotalPages())
                .selectedCourse(normalizedCourse)
                .selectedAuthorId(authorId)
                .selectedQuestionBankId(questionBankId)
                .totalElements(questions.getTotalElements())
                .build();
        filterOptionsService.populateQuestionFilterMetadata(
                dto,
                normalizedCourse
        );
        return dto;
    }

    /**
     * Get duplicates for a specific question.
     * This method retrieves all questions marked as duplicates of the given question.
     *
     * @param questionId The question ID to get duplicates for
     * @return Question DTO containing its linked duplicates, or null if question not found
     */
    @Transactional(readOnly = true)
    public QuestionDto getQuestionWithDuplicates(Long questionId) {
        if (questionId == null) {
            throw new ApiException(ApiErrorCode.INVALID_ARGUMENT, "question id is required");
        }

        try {
            return questionDuplicateLinkService.getQuestionDuplicates(questionId);
        }
        catch (ApiException e) {
            throw e;
        }
        catch (Exception e) {
            logger.atError().setCause(e).addArgument(questionId).log("Error retrieving duplicates for question {}");
            throw new ApiException(ApiErrorCode.INTERNAL_ERROR, "Failed to retrieve question duplicates", e);
        }
    }

    /**
     * Remove a question that is marked as a duplicate.
     * This deletes the question and all its duplication associations.
     *
     * @param questionId The ID of the question to delete
     * @return true if deleted successfully, false otherwise
     */
    @CacheEvict(
            value = {
                    "questions",
                    "allQuestions",
                    "questionsByQuestionBank",
                    "questionsByAuthor",
                    "questionsByAuthorName"
            }, allEntries = true
    )
    @Transactional
    public boolean removeDuplicateQuestion(Long questionId) {
        return deleteQuestionInternal(questionId);
    }

    /**
     * Remove specific duplication links for a question.
     * This keeps the questions but removes the duplication associations.
     *
     * @param questionId   The primary question ID
     * @param duplicateIds List of duplicate question IDs to unlink
     * @return the explicit operation outcome and number of links removed
     */
    @CacheEvict(
            value = {
                    "questions",
                    "allQuestions",
                    "questionsByQuestionBank",
                    "questionsByAuthor",
                    "questionsByAuthorName"
            }, allEntries = true
    )
    @Transactional
    public DuplicateUnlinkResult removeDuplicationLinks(Long questionId, List<Long> duplicateIds) {
        if (questionId == null || duplicateIds == null || duplicateIds.isEmpty()) {
            throw new ApiException(ApiErrorCode.INVALID_ARGUMENT, "question id and duplicate ids are required");
        }
        if (!questionRepository.existsById(questionId)) {
            return DuplicateUnlinkResult.questionNotFound();
        }
        long removedLinks = questionDuplicateLinkService.removeSpecificDuplicateAssociations(questionId, duplicateIds);
        logger.atInfo().addArgument(removedLinks).addArgument(questionId)
                .log("Removed {} duplication links for question {}");
        return DuplicateUnlinkResult.fromRemovedLinks(removedLinks);
    }

    /**
     * Remove all duplication links for a question, regardless of how many exist or which
     * page they would appear on in a paginated UI.
     *
     * @param questionId The primary question ID
     * @return the explicit operation outcome and number of links removed
     */
    @CacheEvict(
            value = {
                    "questions",
                    "allQuestions",
                    "questionsByQuestionBank",
                    "questionsByAuthor",
                    "questionsByAuthorName"
            }, allEntries = true
    )
    @Transactional
    public DuplicateUnlinkResult removeAllDuplicationLinks(Long questionId) {
        if (questionId == null) {
            throw new ApiException(ApiErrorCode.INVALID_ARGUMENT, "question id is required");
        }
        if (!questionRepository.existsById(questionId)) {
            return DuplicateUnlinkResult.questionNotFound();
        }
        long removedLinks = questionDuplicateLinkService.removeAllDuplicateAssociationsForQuestion(questionId);
        logger.atInfo().addArgument(removedLinks).addArgument(questionId).log("Removed {} duplication links for question {}");
        return DuplicateUnlinkResult.fromRemovedLinks(removedLinks);
    }

    /**
     * Get all duplicates for questions in a course.
     * Returns a filtered list of questions that have been marked as duplicates.
     *
     * @param course The course name
     * @return List of questions with duplication errors
     */
    @Transactional(readOnly = true)
    public List<QuestionDto> getQuestionsWithDuplicates(String course) {
        if (course == null || course.trim().isEmpty()) {
            return List.of();
        }

        try {
            Specification<Question> duplicateQuestions = QuestionSpecification
                    .byFilters(course, null, null, null)
                    .and(QuestionSpecification.withDuplicateErrors());
            List<Question> questionsWithDuplicates = questionRepository.findAll(duplicateQuestions).stream()
                    .sorted(QuestionOrdering.byCrtNoThenId())
                    .toList();

            logger.atInfo().addArgument(course).addArgument(questionsWithDuplicates.size()).log("Found {} questions with duplicates in course '{}'");

            return convertQuestionsToEnrichedDtos(questionsWithDuplicates);
        }
        catch (ApiException e) {
            throw e;
        }
        catch (Exception e) {
            logger.atError().setCause(e).addArgument(course).log("Error retrieving questions with duplicates for course '{}'");
            throw new ApiException(ApiErrorCode.INTERNAL_ERROR, "Failed to retrieve question duplicates for course", e);
        }
    }

    private QuestionDto createEnrichedDto(Question question) {
        if (question == null) {
            return null;
        }
        QuestionDto dto = questionMapper.toDto(question);
        questionDtoEnricher.enrichWithErrors(dto, question);
        return dto;
    }

}
