package com.unitbv.myquiz.app.services.course;

import com.unitbv.myquiz.app.services.duplicate.CourseDuplicateManagementService;
import com.unitbv.myquiz.app.services.duplicate.DuplicateRecomputeHistoryService;
import com.unitbv.myquiz.app.services.duplicate.QuestionDuplicateLinkService;

import com.unitbv.myquiz.api.dto.CourseDto;
import com.unitbv.myquiz.api.dto.CourseUpsertDto;
import com.unitbv.myquiz.api.dto.CourseDuplicateRecomputeResultDto;
import com.unitbv.myquiz.api.dto.CourseSourceDto;
import com.unitbv.myquiz.api.dto.DuplicateRecomputeHistoryDto;
import com.unitbv.myquiz.api.dto.DuplicateStatisticsDto;
import com.unitbv.myquiz.api.types.DefaultCourse;
import com.unitbv.myquiz.app.entities.ArchiveImport;
import com.unitbv.myquiz.app.entities.Author;
import com.unitbv.myquiz.app.entities.Course;
import com.unitbv.myquiz.app.entities.Question;
import com.unitbv.myquiz.app.entities.QuestionBank;
import com.unitbv.myquiz.app.entities.QuestionBankAuthor;
import com.unitbv.myquiz.app.mapper.CourseMapper;
import com.unitbv.myquiz.app.repositories.AuthorRepository;
import com.unitbv.myquiz.app.repositories.CourseRepository;
import com.unitbv.myquiz.app.repositories.QuestionBankAuthorRepository;
import com.unitbv.myquiz.app.repositories.QuestionBankRepository;
import com.unitbv.myquiz.app.repositories.QuestionRepository;
import com.unitbv.myquiz.app.specifications.CourseSpecification;
import com.unitbv.myquiz.app.specifications.QuestionBankAuthorSpecification;
import com.unitbv.myquiz.app.specifications.QuestionBankSpecification;
import com.unitbv.myquiz.app.specifications.QuestionSpecification;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.exception.ApiException;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class CourseService {

    private static final Logger log = LoggerFactory.getLogger(CourseService.class);
    private static final String MSG_COURSE_NOT_FOUND_WITH_ID = "Course not found with ID: ";

    private final CourseRepository courseRepository;
    private final QuestionRepository questionRepository;
    private final AuthorRepository authorRepository;
    private final QuestionBankAuthorRepository questionBankAuthorRepository;
    private final QuestionBankRepository questionBankRepository;
    private final CourseMapper courseMapper;
    private final QuestionDuplicateLinkService questionDuplicateLinkService;
    private final CourseDuplicateManagementService courseDuplicateManagementService;
    private final DuplicateRecomputeHistoryService duplicateRecomputeHistoryService;

    @Autowired
    public CourseService(CourseRepository courseRepository, QuestionRepository questionRepository, AuthorRepository authorRepository, QuestionBankAuthorRepository questionBankAuthorRepository,
                         QuestionBankRepository questionBankRepository, CourseMapper courseMapper,
                         QuestionDuplicateLinkService questionDuplicateLinkService,
                         CourseDuplicateManagementService courseDuplicateManagementService,
                         DuplicateRecomputeHistoryService duplicateRecomputeHistoryService) {
        this.courseRepository = courseRepository;
        this.questionRepository = questionRepository;
        this.authorRepository = authorRepository;
        this.questionBankAuthorRepository = questionBankAuthorRepository;
        this.questionBankRepository = questionBankRepository;
        this.courseMapper = courseMapper;
        this.questionDuplicateLinkService = questionDuplicateLinkService;
        this.courseDuplicateManagementService = courseDuplicateManagementService;
        this.duplicateRecomputeHistoryService = duplicateRecomputeHistoryService;
    }


    public List<CourseDto> getAllCourses() {
        List<CourseDto> courseDtos = courseRepository.findAll().stream()
                .map(course -> {
                    CourseDto dto = courseMapper.toDto(course);
                    long count = questionBankRepository.count(QuestionBankSpecification.byCourseId(course.getId()));
                    dto.setQuestionBankCount((int) count);
                    return dto;
                })
                .toList();
        log.atInfo().addArgument(courseDtos.size()).log("Found {} courses");
        return courseDtos;
    }


    @Transactional
    @CacheEvict(value = {"courseNames", "allQuestionBankInfo", "questionBankInfoByCourse", "allAuthorsBasic", "authorsByCourse", "questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    public void deleteCourseById(Long id) {
        // Input validation
        if (id == null) {
            throw new InvalidRequestException("Course ID cannot be null");
        }

        courseRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException(
                ApiErrorCode.COURSE_NOT_FOUND, MSG_COURSE_NOT_FOUND_WITH_ID + id));

        List<QuestionBank> questionBanks = questionBankRepository.findAll(QuestionBankSpecification.byCourseId(id));
        log.atInfo().addArgument(questionBanks.size()).addArgument(id).log("Deleting {} questionBanks for course id={}");
        for (QuestionBank questionBank : questionBanks) {
            deleteQuestionBankData(questionBank.getId());
        }

        courseRepository.deleteById(id);
        log.atInfo().addArgument(id).log("Deleted course with ID: {}");
    }


    @Transactional
    @CacheEvict(value = {"courseNames", "allQuestionBankInfo", "questionBankInfoByCourse", "allAuthorsBasic", "authorsByCourse", "questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    public void deleteCourse(String selectedCourse) {
        // Input validation
        if (selectedCourse == null || selectedCourse.isBlank()) {
            throw new InvalidRequestException("Course name cannot be null or empty");
        }

        try {
            Specification<QuestionBank> questionBankSpecification = QuestionBankSpecification.byCourse(selectedCourse);
            List<QuestionBank> questionBanks = questionBankRepository.findAll(questionBankSpecification);

            if (questionBanks.isEmpty()) {
                log.atWarn().addArgument(selectedCourse).log("No questionBanks found for course {}");
            } else {
                log.atInfo().addArgument(questionBanks.size()).addArgument(selectedCourse).log("Deleting {} questionBanks for course {}");

                for (QuestionBank questionBank : questionBanks) {
                    deleteQuestionBankData(questionBank.getId());
                }
            }

            // Delete course entity
            Specification<Course> courseSpec = CourseSpecification.byCourseName(selectedCourse);
            List<Course> courses = courseRepository.findAll(courseSpec);
            if (!courses.isEmpty()) {
                courseRepository.deleteAll(courses);
                log.atInfo().addArgument(selectedCourse).log("Deleted course: {}");
            } else {
                log.atWarn().addArgument(selectedCourse).log("Course entity {} not found");
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            log.atError().setCause(e).addArgument(selectedCourse).log("Error deleting course: {}");
            throw new CourseDeletionException("Failed to delete course: " + selectedCourse, e);
        }
    }

    /**
     * Helper method to delete all data associated with a QuestionBank.
     * Extracts complex deletion logic from deleteCourse.
     */
    private void deleteQuestionBankData(Long questionBankId) {
        List<QuestionBankAuthor> questionBankAuthors = questionBankAuthorRepository.findAll(
                QuestionBankAuthorSpecification.hasQuestionBankId(questionBankId).and(QuestionBankAuthorSpecification.fetchAuthor()));

        for (QuestionBankAuthor questionBankAuthor : questionBankAuthors) {
            Long questionBankAuthorId = questionBankAuthor.getId();

            // Delete questions
            Specification<Question> questionSpec = QuestionSpecification.byQuestionBankAuthorId(questionBankAuthorId);
            List<Question> questions = questionRepository.findAll(questionSpec);
            for (Question question : questions) {
                questionDuplicateLinkService.removeAllDuplicateAssociationsForQuestion(question.getId());
            }
            questionRepository.deleteAll(questions);

            // Delete orphaned authors
            Author author = questionBankAuthor.getAuthor();
            if (author != null) {
                long countAuthor = questionBankAuthorRepository.count(QuestionBankAuthorSpecification.hasAuthor(author));
                if (countAuthor == 1) {
                    authorRepository.delete(author);
                }
            }

            questionBankAuthorRepository.delete(questionBankAuthor);
        }

        questionBankRepository.deleteById(questionBankId);
    }


    @Transactional(readOnly = true)
    public CourseDto findById(Long id) {
        // Input validation
        if (id == null) {
            throw new InvalidRequestException("Course ID cannot be null");
        }

        Course course = courseRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException(
                ApiErrorCode.COURSE_NOT_FOUND, MSG_COURSE_NOT_FOUND_WITH_ID + id));

        CourseDto dto = courseMapper.toDto(course);
        dto.setSources(extractCourseSources(course));
        return dto;
    }

    private List<CourseSourceDto> extractCourseSources(Course course) {
        List<CourseSourceDto> sources = new ArrayList<>();
        if (course.getQuestionBanks() == null || course.getQuestionBanks().isEmpty()) {
            return sources;
        }

        for (QuestionBank questionBank : course.getQuestionBanks()) {
            // Query database directly for counts to avoid lazy loading issues
            int mcQuestionsCount = (int) questionRepository.count(
                    QuestionSpecification.byQuestionBankId(questionBank.getId())
                            .and(QuestionSpecification.byQuestionType(com.unitbv.myquiz.api.types.QuestionType.MULTICHOICE))
            );
            int tfQuestionsCount = (int) questionRepository.count(
                    QuestionSpecification.byQuestionBankId(questionBank.getId())
                            .and(QuestionSpecification.byQuestionType(com.unitbv.myquiz.api.types.QuestionType.TRUEFALSE))
            );
            int totalQuestionsCount = mcQuestionsCount + tfQuestionsCount;

            // Query database for authors count to avoid lazy loading issues
            int authorsCount = (int) questionBankAuthorRepository.count(
                    QuestionBankAuthorSpecification.hasQuestionBankId(questionBank.getId())
            );

            if (questionBank.getArchiveImports() == null || questionBank.getArchiveImports().isEmpty()) {
                sources.add(new CourseSourceDto(
                        questionBank.getId(),
                        questionBank.getName(),
                        mcQuestionsCount,
                        tfQuestionsCount,
                        totalQuestionsCount,
                        authorsCount,
                        "-"
                ));
                continue;
            }

            for (ArchiveImport archiveImport : questionBank.getArchiveImports()) {
                sources.add(new CourseSourceDto(
                        questionBank.getId(),
                        questionBank.getName(),
                        mcQuestionsCount,
                        tfQuestionsCount,
                        totalQuestionsCount,
                        authorsCount,
                        archiveImport.getFileName()
                ));
            }
        }
        return sources;
    }


    @Transactional
    @CacheEvict(value = "courseNames", allEntries = true)
    public void updateCourseFromInput(Long id, CourseUpsertDto input) {
        if (input == null) {
            throw new InvalidRequestException("CourseUpsertDto cannot be null");
        }
        updateCourse(id, input.toCourseDto());
    }

    @Transactional
    @CacheEvict(value = "courseNames", allEntries = true)
    public void updateCourse(Long id, CourseDto courseDto) {
        // Input validation
        if (id == null) {
            throw new InvalidRequestException("Course ID cannot be null");
        }
        if (courseDto == null) {
            throw new InvalidRequestException("CourseDto cannot be null");
        }

        Course course = courseRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException(
                ApiErrorCode.COURSE_NOT_FOUND, MSG_COURSE_NOT_FOUND_WITH_ID + id));

        course.setCourse(courseDto.getCourse());
        course.setDescription(courseDto.getDescription());
        course.setUniversityYear(courseDto.getUniversityYear());
        course.setSemester(courseDto.getSemester());
        courseRepository.save(course);

        log.atInfo().addArgument(id).log("Course {} updated");
    }


    @Transactional
    @CacheEvict(value = "courseNames", allEntries = true)
    public CourseDto createCourseFromInput(CourseUpsertDto input) {
        if (input == null) {
            throw new InvalidRequestException("CourseUpsertDto cannot be null");
        }
        return createCourse(input.toCourseDto());
    }

    @Transactional
    @CacheEvict(value = "courseNames", allEntries = true)
    public CourseDto createCourse(CourseDto courseDto) {
        // Input validation
        if (courseDto == null) {
            throw new InvalidRequestException("CourseDto cannot be null");
        }
        if (courseDto.getCourse() == null || courseDto.getCourse().isBlank()) {
            throw new InvalidRequestException("Course name cannot be null or empty");
        }

        Specification<Course> spec = CourseSpecification.byCourseName(courseDto.getCourse());
        List<Course> found = courseRepository.findAll(spec);

        if (!found.isEmpty()) {
            log.atWarn().addArgument(courseDto.getCourse()).log("Course {} already exists, returning existing");
            return courseMapper.toDto(found.getFirst());
        }

        log.atInfo().addArgument(courseDto.getCourse()).log("Creating new course: {}");

        Course course = courseMapper.toEntity(courseDto);
        courseRepository.save(course);

        log.atInfo().addArgument(course.getId()).log("Course created with ID: {}");

        return courseMapper.toDto(course);
    }


    public CourseDto createCourseIfNotExists(CourseDto courseDto) {
        // Input validation
        if (courseDto == null) {
            throw new InvalidRequestException("CourseDto cannot be null");
        }
        if (courseDto.getCourse() == null || courseDto.getCourse().isBlank()) {
            throw new InvalidRequestException("Course name cannot be null or empty");
        }

        Specification<Course> spec = CourseSpecification.byCourseName(courseDto.getCourse());
        List<Course> found = courseRepository.findAll(spec);

        if (!found.isEmpty()) {
            Course course = found.getFirst();
            log.atInfo().addArgument(course.getId()).log("Course already exists with ID: {}");
            return courseMapper.toDto(course);
        }

        return createCourseInternal(courseDto);
    }


    @Cacheable("courseNames")
    public List<String> getAllCourseNames() {
        return courseRepository.findAll().stream().map(Course::getCourse).toList();
    }


    public String getCourseName(Long courseId) {
        // Input validation
        if (courseId == null) {
            log.atWarn().log("Course ID is null");
            return "";
        }

        return courseRepository.findById(courseId).map(Course::getCourse).orElse("");
    }

    @Transactional
    @CacheEvict(value = "courseNames", allEntries = true)
    public Course getOrCreateCourseEntity(String courseName) {
        if (courseName == null || courseName.isBlank()) {
            throw new InvalidRequestException("Course name cannot be null or empty");
        }

        return courseRepository.findByCourseIgnoreCase(courseName).orElseGet(() -> {
            Course course = new Course();
            course.setCourse(courseName);
            return courseRepository.save(course);
        });
    }

    @Transactional
    public CourseDuplicateRecomputeResultDto recomputeDuplicatesForCourse(Long courseId) {
        return courseDuplicateManagementService.recomputeForCourse(courseId);
    }

    @Transactional
    public CourseDuplicateRecomputeResultDto recomputeDuplicatesForCourseWithStrategy(Long courseId, String strategy) {
        return courseDuplicateManagementService.recomputeForCourse(courseId, strategy);
    }

    @Transactional(readOnly = true)
    public DuplicateStatisticsDto getDuplicateStatistics(Long courseId) {
        return courseDuplicateManagementService.getStatistics(courseId);
    }

    @Transactional(readOnly = true)
    public DuplicateStatisticsDto getDuplicateStatistics(String courseName) {
        return courseDuplicateManagementService.getStatistics(courseName);
    }

    @Transactional
    public int clearDuplicatesForCourse(Long courseId) {
        return courseDuplicateManagementService.clearForCourse(courseId);
    }

    @Transactional
    public int clearDuplicatesForCourse(String courseName) {
        return courseDuplicateManagementService.clearForCourse(courseName);
    }

    @Transactional
    public CourseDuplicateRecomputeResultDto recomputeDuplicatesForCourse(String courseName) {
        return courseDuplicateManagementService.recomputeForCourse(courseName);
    }

    @Transactional
    public CourseDuplicateRecomputeResultDto recomputeDuplicatesForCourse(String courseName, String strategy) {
        return courseDuplicateManagementService.recomputeForCourse(courseName, strategy);
    }

    @Transactional
    public CourseDuplicateRecomputeResultDto recomputeDuplicatesForQuestionBank(Long questionBankId, String strategy) {
        return courseDuplicateManagementService.recomputeForQuestionBank(questionBankId, strategy);
    }

    @Transactional(readOnly = true)
    public DuplicateStatisticsDto getDuplicateStatisticsForQuestionBank(Long questionBankId) {
        return courseDuplicateManagementService.getQuestionBankStatistics(questionBankId);
    }

    @Transactional
    public int clearDuplicatesForQuestionBank(Long questionBankId) {
        return courseDuplicateManagementService.clearForQuestionBank(questionBankId);
    }

    @Transactional
    public CourseDuplicateRecomputeResultDto recomputeDuplicatesForAuthor(Long questionBankId, Long authorId, String strategy) {
        return courseDuplicateManagementService.recomputeForAuthor(questionBankId, authorId, strategy);
    }

    @Transactional(readOnly = true)
    public DuplicateStatisticsDto getDuplicateStatisticsForAuthor(Long questionBankId, Long authorId) {
        return courseDuplicateManagementService.getAuthorStatistics(questionBankId, authorId);
    }

    @Transactional
    public int clearDuplicatesForAuthor(Long questionBankId, Long authorId) {
        return courseDuplicateManagementService.clearForAuthor(questionBankId, authorId);
    }

    private CourseDto createCourseInternal(CourseDto courseDto) {
        log.atInfo().addArgument(courseDto.getCourse()).log("Creating new course: {}");

        Course course = courseMapper.toEntity(courseDto);
        courseRepository.save(course);

        log.atInfo().addArgument(course.getId()).log("Course created with ID: {}");
        return courseMapper.toDto(course);
    }

    private static class CourseDeletionException extends ApiException {
        CourseDeletionException(String message, Throwable cause) {
            super(ApiErrorCode.INTERNAL_ERROR, message, cause);
        }
    }

    // ---- Recompute History ----

    /**
     * Saves a duplicate recompute result as a history entry.
     */
    @Transactional
    public DuplicateRecomputeHistoryDto saveRecomputeHistory(CourseDuplicateRecomputeResultDto result,
                                                              String strategy,
                                                              Long courseId,
                                                              Long questionBankId,
                                                              Long authorId) {
        DuplicateRecomputeHistoryDto saved = duplicateRecomputeHistoryService.saveRecomputeHistory(
                result, strategy, courseId, questionBankId, authorId);
        log.atInfo().addArgument(saved.getId()).addArgument(saved.getCourseName())
                .log("Saved recompute history entry id={} for course '{}'");
        return saved;
    }

    /**
     * Returns all recompute history entries ordered by savedAt descending.
     */
    @Transactional(readOnly = true)
    public List<DuplicateRecomputeHistoryDto> getRecomputeHistory() {
        return duplicateRecomputeHistoryService.getRecomputeHistory();
    }

    /**
     * Deletes a recompute history entry by ID.
     */
    @Transactional
    public void deleteRecomputeHistoryEntry(Long id) {
        duplicateRecomputeHistoryService.deleteRecomputeHistoryEntry(id);
        log.atInfo().addArgument(id).log("Deleted recompute history entry id={}");
    }

    @Transactional
    @CacheEvict(value = "courseNames", allEntries = true)
    public int createDefaultCourses() {
        int createdCount = 0;
        for (DefaultCourse defaultCourse : DefaultCourse.getAllCourses()) {
            CourseDto courseDto = new CourseDto();
            courseDto.setCourse(defaultCourse.getCourseName());
            if (courseDto.getCourse() != null && !courseDto.getCourse().isBlank()) {
                Specification<Course> spec = CourseSpecification.byCourseName(defaultCourse.getCourseName());
                List<Course> found = courseRepository.findAll(spec);
                if (found.isEmpty()) {
                    CourseDto created = createCourseInternal(courseDto);
                    if (created != null) {
                        createdCount++;
                    }
                }
            }
        }
        log.atInfo().addArgument(createdCount).log("Created {} default courses");
        return createdCount;
    }

}
