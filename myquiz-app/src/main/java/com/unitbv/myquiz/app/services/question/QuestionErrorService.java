package com.unitbv.myquiz.app.services.question;

import com.unitbv.myquiz.app.services.course.CourseService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankService;

import com.unitbv.myquiz.app.util.MyUtil;

import com.unitbv.myquiz.api.dto.QuestionErrorDto;
import com.unitbv.myquiz.api.dto.QuestionErrorFilterRequestDto;
import com.unitbv.myquiz.api.dto.QuestionErrorFilterResponseDto;
import com.unitbv.myquiz.api.dto.CourseOptionDto;
import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.api.types.QuestionType;
import com.unitbv.myquiz.api.types.ResolutionStatus;
import com.unitbv.myquiz.api.util.PaginationParams;
import com.unitbv.myquiz.api.util.PaginationSupport;
import com.unitbv.myquiz.api.util.PaginationResult;
import com.unitbv.myquiz.app.entities.Question;
import com.unitbv.myquiz.app.entities.QuestionBankAuthor;
import com.unitbv.myquiz.app.entities.QuestionError;
import com.unitbv.myquiz.app.repositories.QuestionErrorRepository;
import com.unitbv.myquiz.app.repositories.QuestionRepository;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class QuestionErrorService {

    private static final Logger log = LoggerFactory.getLogger(QuestionErrorService.class);

    private final QuestionErrorRepository questionErrorRepository;
    private final QuestionRepository questionRepository;
    private final QuestionBankService questionBankService;
    private final CourseService courseService;

    public QuestionErrorService(QuestionErrorRepository questionErrorRepository, QuestionRepository questionRepository,
                                @Lazy QuestionBankService questionBankService,
                                CourseService courseService) {
        this.questionErrorRepository = questionErrorRepository;
        this.questionRepository = questionRepository;
        this.questionBankService = questionBankService;
        this.courseService = courseService;
    }

    @CacheEvict(value = {"questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    @Transactional
    public void addAuthorError(QuestionBankAuthor questionBankAuthor, Question question, String description) {
        if (questionBankAuthor == null) {
            throw new InvalidRequestException("questionBankAuthor is required");
        }
        if (question == null) {
            throw new InvalidRequestException("question is required");
        }
        if (description == null || description.isBlank()) {
            throw new InvalidRequestException("error description is required");
        }

        if (question.getQuestionBankAuthor() == null) {
            question.setQuestionBankAuthor(questionBankAuthor);
        }
        if (question.getType() == null) {
            question.setType(QuestionType.UNKNOWN);
        }
        if (question.getId() == null) {
            question = questionRepository.save(question);
        }

        QuestionError questionError = new QuestionError();
        questionError.setQuestion(question);
        questionError.setRowNumber(question.getCrtNo());
        questionError.setDescription(getDescriptionWithTitle(question, description));
        questionErrorRepository.save(questionError);
    }

    private String getDescriptionWithTitle(Question question, String description) {
        String title = (question != null && question.getTitle() != null) ? question.getTitle() : "";
        return title.isEmpty() ? description : description + " [" + title + "]";
    }

    public QuestionErrorFilterResponseDto getAuthorErrors(String selectedCourse, Long selectedCourseId, String selectedAuthor, Long selectedQuestionBankId, Integer page, Integer pageSize) {
        List<QuestionError> all = selectedQuestionBankId != null ? questionErrorRepository.findByQuestionQuestionBankAuthorQuestionBankId(selectedQuestionBankId) : questionErrorRepository.findAll();

        List<QuestionError> filtered = all.stream().filter(this::isVisibleError).filter(error -> matchCourse(error, selectedCourse)).filter(error -> matchAuthor(error, selectedAuthor)).sorted(
                Comparator.comparing(QuestionError::getRowNumber, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(QuestionError::getId, Comparator.nullsLast(Long::compareTo))).toList();

        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        PaginationResult<QuestionError> pageResult = PaginationSupport.paginate(filtered, pagination);

        List<QuestionErrorDto> dtos = pageResult.items().stream().map(this::mapToQuestionErrorDto).toList();
        Set<String> authorNames = filtered.stream().map(this::resolveAuthorName).filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));

        QuestionErrorFilterResponseDto dto = new QuestionErrorFilterResponseDto();
        dto.setCourse(selectedCourse);
        dto.setSelectedCourseId(selectedCourseId);
        dto.setAuthorName(selectedAuthor);
        dto.setSelectedQuestionBankId(selectedQuestionBankId);
        dto.setQuestionErrors(dtos);
        dto.setAuthorNames(new ArrayList<>(authorNames));
        dto.setCourses(courseService.getAllCourses().stream().map(CourseOptionDto::from).toList());
        dto.setQuestionBanks(selectedCourse != null && !selectedCourse.isBlank() ? questionBankService.getQuestionBankInfoByCourse(selectedCourse) : List.of());
        dto.setQuestionErrorsByAuthor(groupByAuthor(dtos));
        dto.setPage(pageResult.page());
        dto.setPageSize(pageResult.pageSize());
        dto.setTotalElements(pageResult.totalElements());
        dto.setTotalPages(pageResult.totalPages());
        return dto;
    }

    @Transactional(readOnly = true)
    public QuestionErrorFilterResponseDto filter(QuestionErrorFilterRequestDto filterInput) {
        log.atDebug().log("Filtering question errors with input: {}", filterInput);
        if (filterInput == null) {
            throw new InvalidRequestException("question error filter payload is required");
        }
        String selectedCourse = filterInput.getCourse();
        Long selectedCourseId = filterInput.getCourseId();
        if (selectedCourseId != null) {
            selectedCourse = courseService.getCourseName(selectedCourseId);
            if (selectedCourse == null || selectedCourse.isBlank()) {
                throw new ResourceNotFoundException(ApiErrorCode.COURSE_NOT_FOUND, "course id=" + selectedCourseId);
            }
        }
        return getAuthorErrors(selectedCourse, selectedCourseId, filterInput.getAuthor(), filterInput.getQuestionBankId(), filterInput.getPage(), filterInput.getPageSize());
    }

    public List<QuestionErrorDto> getErrorsByQuestionBankId(Long questionBankId) {
        if (questionBankId == null) {
            throw new InvalidRequestException("questionBank id is required");
        }
        return questionErrorRepository.findByQuestionQuestionBankAuthorQuestionBankId(questionBankId).stream().filter(this::isVisibleError).map(this::mapToQuestionErrorDto).sorted(
                Comparator.comparing(QuestionErrorDto::getRow, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(QuestionErrorDto::getId, Comparator.nullsLast(Long::compareTo))).toList();
    }

    public int countErrorsByAuthorAndQuestionBank(Long authorId, Long questionBankId) {
        if (authorId == null || questionBankId == null) {
            throw new InvalidRequestException("author id and questionBank id are required");
        }
        return (int) questionErrorRepository.findByQuestionQuestionBankAuthorQuestionBankIdAndQuestionQuestionBankAuthorAuthorId(questionBankId, authorId)
                .stream()
                .filter(this::isVisibleError)
                .count();
    }

    public List<QuestionErrorDto> getErrorsByQuestionBankAndAuthor(Long questionBankId, Long authorId) {
        if (questionBankId == null || authorId == null) {
            throw new InvalidRequestException("questionBank id and author id are required");
        }
        return questionErrorRepository.findByQuestionQuestionBankAuthorQuestionBankIdAndQuestionQuestionBankAuthorAuthorId(questionBankId, authorId).stream().filter(this::isVisibleError).map(this::mapToQuestionErrorDto).sorted(
                Comparator.comparing(QuestionErrorDto::getRow, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(QuestionErrorDto::getId, Comparator.nullsLast(Long::compareTo))).toList();
    }

    public List<QuestionErrorDto> getErrorsForQuestionBankAuthor(Long questionBankAuthorId) {
        if (questionBankAuthorId == null) {
            throw new InvalidRequestException("questionBankAuthor id is required");
        }
        return questionErrorRepository.findByQuestionQuestionBankAuthorId(questionBankAuthorId).stream().filter(this::isVisibleError).map(this::mapToQuestionErrorDto).sorted(
                Comparator.comparing(QuestionErrorDto::getRow, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(QuestionErrorDto::getId, Comparator.nullsLast(Long::compareTo))).toList();
    }

    @CacheEvict(value = {"questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    @Transactional
    public QuestionErrorDto resolveErrorById(Long id) {
        if (id == null) {
            throw new InvalidRequestException("question error id is required");
        }
        QuestionError error = questionErrorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ApiErrorCode.RESOURCE_NOT_FOUND, "question error id=" + id));
        error.setStatus(ControllerSettings.ERROR_STATUS_RESOLVED);
        QuestionError saved = questionErrorRepository.save(error);
        return mapToQuestionErrorDto(saved);
    }

    @CacheEvict(value = {"questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    @Transactional
    public boolean deleteErrorById(Long id) {
        if (id == null) {
            throw new InvalidRequestException("question error id is required");
        }
        if (!questionErrorRepository.existsById(id)) {
            return false;
        }
        questionErrorRepository.deleteById(id);
        return true;
    }

    public QuestionErrorDto getErrorById(Long id) {
        if (id == null) {
            throw new InvalidRequestException("question error id is required");
        }
        return questionErrorRepository.findById(id).filter(this::isVisibleError).map(this::mapToQuestionErrorDto).orElse(null);
    }

    public List<QuestionErrorDto> getAllErrors() {
        return questionErrorRepository.findAll().stream().filter(this::isVisibleError).map(this::mapToQuestionErrorDto).sorted(
                Comparator.comparing(QuestionErrorDto::getRow, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(QuestionErrorDto::getId, Comparator.nullsLast(Long::compareTo))).toList();
    }

    public int countVisibleErrorsForQuestionBankAuthor(Long questionBankAuthorId) {
        if (questionBankAuthorId == null) {
            throw new InvalidRequestException("questionBankAuthor id is required");
        }
        return (int) questionErrorRepository.findByQuestionQuestionBankAuthorId(questionBankAuthorId)
                .stream()
                .filter(this::isVisibleError)
                .count();
    }

    private boolean matchCourse(QuestionError error, String selectedCourse) {
        if (selectedCourse == null || selectedCourse.isBlank()) {
            return true;
        }

        String normalizedSelectedCourse = selectedCourse.trim();
        QuestionBankAuthor questionBankAuthor = error != null && error.getQuestion() != null
                ? error.getQuestion().getQuestionBankAuthor()
                : null;

        if (questionBankAuthor == null || questionBankAuthor.getQuestionBank() == null) {
            return false;
        }

        String questionBankCourse = questionBankAuthor.getQuestionBank().getCourseName();
        return questionBankCourse != null && questionBankCourse.trim().equalsIgnoreCase(normalizedSelectedCourse);
    }

    private boolean matchAuthor(QuestionError error, String selectedAuthor) {
        if (selectedAuthor == null || selectedAuthor.isBlank()) {
            return true;
        }
        String authorName = resolveAuthorName(error);
        return authorName != null && authorName.toLowerCase().contains(selectedAuthor.toLowerCase());
    }

    private String resolveAuthorName(QuestionError error) {
        QuestionBankAuthor qa = error.getQuestion() != null ? error.getQuestion().getQuestionBankAuthor() : null;
        if (qa == null || qa.getAuthor() == null) {
            return ControllerSettings.UNKNOWN;
        }
        return qa.getAuthor().getName();
    }

    private Map<String, List<QuestionErrorDto>> groupByAuthor(List<QuestionErrorDto> dtos) {
        Map<String, List<QuestionErrorDto>> grouped = new LinkedHashMap<>();
        for (QuestionErrorDto dto : dtos) {
            grouped.computeIfAbsent(dto.getAuthorName(), key -> new ArrayList<>()).add(dto);
        }
        return grouped;
    }

    private boolean isVisibleError(QuestionError error) {
        return error != null && !MyUtil.isDuplicateValidationError(error.getDescription());
    }

    private QuestionErrorDto mapToQuestionErrorDto(QuestionError error) {
        QuestionBankAuthor qa = error.getQuestion() != null ? error.getQuestion().getQuestionBankAuthor() : null;
        String authorName = ControllerSettings.UNKNOWN;
        Long authorId = null;
        String questionBankName = null;
        Long questionBankId = null;

        if (qa != null) {
            if (qa.getAuthor() != null) {
                authorName = qa.getAuthor().getName() != null ? qa.getAuthor().getName() : ControllerSettings.UNKNOWN;
                authorId = qa.getAuthor().getId();
            }
            if (qa.getQuestionBank() != null) {
                questionBankName = qa.getQuestionBank().getName();
                questionBankId = qa.getQuestionBank().getId();
            }
        }

        return QuestionErrorDto.builder()
                .id(error.getId())
                .description(error.getDescription())
                .row(error.getRowNumber())
                .authorName(authorName)
                .authorId(authorId)
                .questionBankName(questionBankName)
                .questionBankId(questionBankId)
                .questionId(error.getQuestion() != null ? error.getQuestion().getId() : null)
                .errorCode("QUESTION_ERROR")
                .status(ResolutionStatus.fromValue(error.getStatus() != null ? error.getStatus() : ControllerSettings.ERROR_STATUS_OPEN))
                .dateCreated(error.getCreatedAt())
                .questionType(error.getQuestion() != null ? error.getQuestion().getType() : null)
                .build();
    }
}
