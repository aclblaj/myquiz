package com.unitbv.myquiz.app.services.duplicate;

import com.unitbv.myquiz.app.util.MyUtil;

import com.unitbv.myquiz.api.dto.CourseDuplicateRecomputeResultDto;
import com.unitbv.myquiz.api.dto.DuplicateRecomputeSummaryDto;
import com.unitbv.myquiz.api.dto.DuplicateStatisticsDto;
import com.unitbv.myquiz.app.entities.Course;
import com.unitbv.myquiz.app.entities.Question;
import com.unitbv.myquiz.app.entities.QuestionBank;
import com.unitbv.myquiz.app.repositories.CourseRepository;
import com.unitbv.myquiz.app.repositories.QuestionBankRepository;
import com.unitbv.myquiz.app.repositories.QuestionDuplicateRepository;
import com.unitbv.myquiz.app.repositories.QuestionErrorRepository;
import com.unitbv.myquiz.app.repositories.QuestionRepository;
import com.unitbv.myquiz.app.specifications.QuestionSpecification;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

@Service
public class CourseDuplicateManagementService {

    private static final Logger log = LoggerFactory.getLogger(CourseDuplicateManagementService.class);

    private final CourseRepository courseRepository;
    private final QuestionRepository questionRepository;
    private final QuestionBankRepository questionBankRepository;
    private final QuestionDuplicationService questionDuplicationService;
    private final ExactDuplicateQuestionDeletionService exactDuplicateQuestionDeletionService;
    private final QuestionDuplicateRepository questionDuplicateRepository;
    private final QuestionErrorRepository questionErrorRepository;

    public CourseDuplicateManagementService(
            CourseRepository courseRepository,
            QuestionRepository questionRepository,
            QuestionBankRepository questionBankRepository,
            QuestionDuplicationService questionDuplicationService,
            ExactDuplicateQuestionDeletionService exactDuplicateQuestionDeletionService,
            QuestionDuplicateRepository questionDuplicateRepository,
            QuestionErrorRepository questionErrorRepository) {
        this.courseRepository = courseRepository;
        this.questionRepository = questionRepository;
        this.questionBankRepository = questionBankRepository;
        this.questionDuplicationService = questionDuplicationService;
        this.exactDuplicateQuestionDeletionService = exactDuplicateQuestionDeletionService;
        this.questionDuplicateRepository = questionDuplicateRepository;
        this.questionErrorRepository = questionErrorRepository;
    }

    @Transactional
    public CourseDuplicateRecomputeResultDto recomputeForCourse(Long courseId) {
        Course course = getCourseOrThrow(courseId);
        OffsetDateTime startedAt = OffsetDateTime.now();
        long startedMs = System.currentTimeMillis();
        DuplicateRecomputeSummaryDto summary = questionDuplicationService
                .recomputeDuplicatesForCourse(course.getCourse());
        return buildRecomputeResult(course.getCourse(), course.getId(), startedAt,
                OffsetDateTime.now(), System.currentTimeMillis() - startedMs, summary);
    }

    @Transactional
    public CourseDuplicateRecomputeResultDto recomputeForCourse(Long courseId, String strategy) {
        Course course = getCourseOrThrow(courseId);
        OffsetDateTime startedAt = OffsetDateTime.now();
        long startedMs = System.currentTimeMillis();
        DuplicateRecomputeSummaryDto summary = questionDuplicationService
                .recomputeDuplicatesForCourse(course.getCourse(), strategy);
        return buildRecomputeResult(course.getCourse(), course.getId(), startedAt,
                OffsetDateTime.now(), System.currentTimeMillis() - startedMs, summary);
    }

    @Transactional
    public CourseDuplicateRecomputeResultDto recomputeForCourse(String courseName) {
        validateCourseName(courseName);
        return executeRecompute(courseName, null,
                () -> questionDuplicationService.recomputeDuplicatesForCourse(courseName));
    }

    @Transactional
    public CourseDuplicateRecomputeResultDto recomputeForCourse(String courseName, String strategy) {
        validateCourseName(courseName);
        return executeRecompute(courseName, null,
                () -> questionDuplicationService.recomputeDuplicatesForCourse(courseName, strategy));
    }

    @Transactional
    public CourseDuplicateRecomputeResultDto recomputeForQuestionBank(Long questionBankId, String strategy) {
        QuestionBank questionBank = getQuestionBankOrThrow(questionBankId);
        String courseName = questionBank.getCourseName();
        List<Question> questions = loadScopedQuestions(null, null, questionBankId);
        Long courseId = questionBank.getCourse() != null ? questionBank.getCourse().getId() : null;
        return executeRecompute(courseName, courseId,
                () -> questionDuplicationService.recomputeDuplicatesForQuestionList(courseName, questions, strategy));
    }

    @Transactional
    public CourseDuplicateRecomputeResultDto recomputeForAuthor(Long questionBankId, Long authorId, String strategy) {
        validateQuestionBankId(questionBankId);
        if (authorId == null) {
            throw new InvalidRequestException("Author ID cannot be null");
        }
        QuestionBank questionBank = getQuestionBankOrThrow(questionBankId);
        String courseName = questionBank.getCourseName();
        List<Question> questions = loadScopedQuestions(courseName, authorId, questionBankId);
        Long courseId = questionBank.getCourse() != null ? questionBank.getCourse().getId() : null;
        return executeRecompute(courseName, courseId,
                () -> questionDuplicationService.recomputeDuplicatesForQuestionList(courseName, questions, strategy));
    }

    @Transactional(readOnly = true)
    public DuplicateStatisticsDto getStatistics(Long courseId) {
        Course course = getCourseOrThrow(courseId);
        return buildDuplicateStatistics(course.getCourse(), loadScopedQuestions(course.getCourse(), null, null));
    }

    @Transactional(readOnly = true)
    public DuplicateStatisticsDto getStatistics(String courseName) {
        validateCourseName(courseName);
        return buildDuplicateStatistics(courseName, loadScopedQuestions(courseName, null, null));
    }

    @Transactional(readOnly = true)
    public DuplicateStatisticsDto getQuestionBankStatistics(Long questionBankId) {
        QuestionBank questionBank = getQuestionBankOrThrow(questionBankId);
        return buildDuplicateStatistics(questionBank.getCourseName(),
                loadScopedQuestions(null, null, questionBankId));
    }

    @Transactional(readOnly = true)
    public DuplicateStatisticsDto getAuthorStatistics(Long questionBankId, Long authorId) {
        if (authorId == null) {
            throw new InvalidRequestException("Author ID cannot be null");
        }
        QuestionBank questionBank = getQuestionBankOrThrow(questionBankId);
        return buildDuplicateStatistics(questionBank.getCourseName(),
                loadScopedQuestions(questionBank.getCourseName(), authorId, questionBankId));
    }

    @CacheEvict(value = {"questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    @Transactional
    public int clearForCourse(Long courseId) {
        Course course = getCourseOrThrow(courseId);
        DuplicateClearSummary summary = clearDuplicatesForQuestions(
                loadScopedQuestions(course.getCourse(), null, null));
        logClear(summary, "course", course.getCourse());
        return summary.duplicateLinksRemoved();
    }

    @CacheEvict(value = {"questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    @Transactional
    public int clearForCourse(String courseName) {
        validateCourseName(courseName);
        DuplicateClearSummary summary = clearDuplicatesForQuestions(
                loadScopedQuestions(courseName, null, null));
        logClear(summary, "course", courseName);
        return summary.duplicateLinksRemoved();
    }

    @CacheEvict(value = {"questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    @Transactional
    public int clearForQuestionBank(Long questionBankId) {
        getQuestionBankOrThrow(questionBankId);
        DuplicateClearSummary summary = clearDuplicatesForQuestions(
                loadScopedQuestions(null, null, questionBankId));
        logClear(summary, "questionBank", questionBankId);
        return summary.duplicateLinksRemoved();
    }

    @CacheEvict(value = {"questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    @Transactional
    public int clearForAuthor(Long questionBankId, Long authorId) {
        validateQuestionBankId(questionBankId);
        if (authorId == null) {
            throw new InvalidRequestException("Author ID cannot be null");
        }
        QuestionBank questionBank = getQuestionBankOrThrow(questionBankId);
        DuplicateClearSummary summary = clearDuplicatesForQuestions(
                loadScopedQuestions(questionBank.getCourseName(), authorId, questionBankId));
        log.atInfo().addArgument(summary.duplicateLinksRemoved()).addArgument(summary.duplicateErrorsRemoved())
                .addArgument(authorId).addArgument(questionBankId)
                .log("Cleared {} duplicate links and {} duplicate errors for author '{}' in questionBank '{}'");
        return summary.duplicateLinksRemoved();
    }

    @Transactional(readOnly = true)
    public int loadCourseQuestionCount(String courseName) {
        validateCourseName(courseName);
        return loadScopedQuestions(courseName, null, null).size();
    }

    @Transactional
    public int deleteExactDuplicatesInCourse(Long courseId) {
        Course course = getCourseOrThrow(courseId);
        List<Question> questions = loadScopedQuestions(course.getCourse(), null, null);
        if (questions.isEmpty()) {
            log.atInfo().addArgument(course.getCourse())
                    .log("No questions found in course '{}' to delete duplicates");
            return 0;
        }
        int deletedCount = exactDuplicateQuestionDeletionService.deleteExactDuplicates(questions);
        log.atInfo().addArgument(deletedCount).addArgument(course.getCourse())
                .log("Deleted {} duplicate questions from course '{}'");
        return deletedCount;
    }

    private Course getCourseOrThrow(Long courseId) {
        if (courseId == null) {
            throw new InvalidRequestException("Course ID cannot be null");
        }
        return courseRepository.findById(courseId).orElseThrow(() -> new ResourceNotFoundException(
                ApiErrorCode.COURSE_NOT_FOUND, "Course not found with ID: " + courseId));
    }

    private QuestionBank getQuestionBankOrThrow(Long questionBankId) {
        validateQuestionBankId(questionBankId);
        return questionBankRepository.findById(questionBankId).orElseThrow(() -> new ResourceNotFoundException(
                ApiErrorCode.QUESTION_BANK_NOT_FOUND, "QuestionBank not found with ID: " + questionBankId));
    }

    private void validateQuestionBankId(Long questionBankId) {
        if (questionBankId == null) {
            throw new InvalidRequestException("QuestionBank ID cannot be null");
        }
    }

    private List<Question> loadScopedQuestions(String courseName, Long authorId, Long questionBankId) {
        return questionRepository.findAll(
                QuestionSpecification.byFilters(courseName, authorId, questionBankId, null));
    }

    private List<Long> extractQuestionIds(List<Question> questions) {
        return questions.stream().map(Question::getId).filter(Objects::nonNull).toList();
    }

    private long countQuestionsWithDuplicateErrors(List<Question> questions) {
        return questions.stream()
                .filter(question -> question.getQuestionErrors() != null
                        && question.getQuestionErrors().stream()
                        .anyMatch(error -> isDuplicateError(error.getDescription())))
                .count();
    }

    private boolean isDuplicateError(String description) {
        return MyUtil.isDuplicateValidationError(description)
                || (description != null && (description.startsWith(
                        "Reformulate question - Title already exists")
                        || description.startsWith("Reformulate question - Answer already exists")));
    }

    private long countDuplicateLinks(List<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return 0;
        }
        return questionDuplicateRepository
                .findByQuestionIdInOrDuplicateQuestionIdIn(questionIds, questionIds).size();
    }

    private DuplicateStatisticsDto buildDuplicateStatistics(String courseName, List<Question> questions) {
        return new DuplicateStatisticsDto(courseName, questions.size(),
                (int) countQuestionsWithDuplicateErrors(questions),
                countDuplicateLinks(extractQuestionIds(questions)));
    }

    private DuplicateClearSummary clearDuplicatesForQuestions(List<Question> questions) {
        List<Long> questionIds = extractQuestionIds(questions);
        if (questionIds.isEmpty()) {
            return new DuplicateClearSummary(0, 0);
        }

        int deletedLinks = (int) questionDuplicateRepository
                .deleteByQuestionIdInOrDuplicateQuestionIdIn(questionIds, questionIds);
        int deletedErrors = Math.toIntExact(
                questionErrorRepository.deleteByQuestionIdInAndDescriptionStartingWith(
                        questionIds, MyUtil.REFORMULATE_QUESTION_TITLE_ALREADY_EXISTS)
                        + questionErrorRepository.deleteByQuestionIdInAndDescriptionStartingWith(
                        questionIds, MyUtil.REFORMULATE_QUESTION_ANSWER_ALREADY_EXISTS));
        return new DuplicateClearSummary(deletedLinks, deletedErrors);
    }

    private void logClear(DuplicateClearSummary summary, String scopeType, Object scope) {
        log.atInfo().addArgument(summary.duplicateLinksRemoved()).addArgument(summary.duplicateErrorsRemoved())
                .addArgument(scope).log("Cleared {} duplicate links and {} duplicate errors for " + scopeType + " '{}'");
    }

    private CourseDuplicateRecomputeResultDto executeRecompute(
            String courseName,
            Long courseId,
            Supplier<DuplicateRecomputeSummaryDto> recomputeAction) {
        OffsetDateTime startedAt = OffsetDateTime.now();
        long startedMs = System.currentTimeMillis();
        DuplicateRecomputeSummaryDto summary = recomputeAction.get();
        return buildRecomputeResult(courseName, courseId, startedAt, OffsetDateTime.now(),
                System.currentTimeMillis() - startedMs, summary);
    }

    private CourseDuplicateRecomputeResultDto buildRecomputeResult(
            String courseName,
            Long courseId,
            OffsetDateTime startedAt,
            OffsetDateTime endedAt,
            long durationMs,
            DuplicateRecomputeSummaryDto summary) {
        return CourseDuplicateRecomputeResultDto.from(
                courseId, courseName, startedAt, endedAt, durationMs, summary);
    }

    private void validateCourseName(String courseName) {
        if (courseName == null || courseName.isBlank()) {
            throw new InvalidRequestException("Course name cannot be null or empty");
        }
    }

    private record DuplicateClearSummary(int duplicateLinksRemoved, int duplicateErrorsRemoved) {
    }
}
