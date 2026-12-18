package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.dto.AuthorDto;
import com.unitbv.myquiz.api.dto.AuthorFilterRequestDto;
import com.unitbv.myquiz.api.dto.AuthorFilterResponseDto;
import com.unitbv.myquiz.api.dto.CourseDto;
import com.unitbv.myquiz.api.dto.CourseDuplicateRecomputeResultDto;
import com.unitbv.myquiz.api.dto.DuplicateRecomputeHistoryDto;
import com.unitbv.myquiz.api.dto.DuplicateStatisticsDto;
import com.unitbv.myquiz.api.dto.QuestionBankFilterRequestDto;
import com.unitbv.myquiz.api.dto.QuestionBankFilterResponseDto;
import com.unitbv.myquiz.api.dto.QuestionBankOptionDto;
import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.api.types.DuplicateComparisonStrategy;
import com.unitbv.myquiz.api.util.PaginationParams;
import com.unitbv.myquiz.api.util.PaginationResult;
import com.unitbv.myquiz.api.util.PaginationSupport;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.pagination.PaginationView;
import com.unitbv.myquiz.thy.service.BusinessApiClient;
import com.unitbv.myquiz.thy.service.SessionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Thymeleaf controller for duplicate management operations.
 * Handles duplicate comparison, statistics display, clearing, and recompute history.
 * Supports filtering by course, question bank, or author.
 */
@Controller
@RequestMapping("/duplicate-management")
public class ThyDuplicateManagementController {

    private static final Logger log = LoggerFactory.getLogger(ThyDuplicateManagementController.class);

    private final BusinessApiClient businessApiClient;
    private final SessionService sessionService;
    private final ApiErrorTranslator errorTranslator;

    @Value("${MYQUIZ_API_BASE_URL}")
    private String apiBaseUrl;

    @Autowired
    public ThyDuplicateManagementController(BusinessApiClient businessApiClient, SessionService sessionService,
                                             ApiErrorTranslator errorTranslator) {
        this.businessApiClient = businessApiClient;
        this.sessionService = sessionService;
        this.errorTranslator = errorTranslator;
    }

    @GetMapping
    public String showDuplicateManagement(
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) Long questionBankId,
            @RequestParam(required = false) Long authorId,
            @RequestParam(required = false) String strategy,
            @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
            @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
            Model model) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        String selectedStrategy = resolveStrategy(strategy);
        try {
            populateFilterModel(model, courseId, questionBankId, authorId, selectedStrategy);
            loadHistory(model, page, pageSize, courseId, questionBankId, authorId, selectedStrategy);
            return ControllerSettings.VIEW_DUPLICATE_RECOMPUTE;
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = translateError(e, ControllerSettings.MSG_ERROR_LOADING_PAGE_RETRY);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            if (error.code() == ApiErrorCode.AUTHENTICATION_REQUIRED) {
                sessionService.invalidateCurrentSession();
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            populateFilterModelDefaults(model, courseId, questionBankId, authorId, selectedStrategy);
            return ControllerSettings.VIEW_DUPLICATE_RECOMPUTE;
        }
    }

    @PostMapping("/recompute")
    public String recomputeDuplicates(
            @RequestParam(required = false) Long courseId,
            @RequestParam(ControllerSettings.PARAM_STRATEGY) String strategy,
            @RequestParam(ControllerSettings.PARAM_ACTION) String action,
            @RequestParam(required = false) Long questionBankId,
            @RequestParam(required = false) Long authorId,
            @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
            @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
            Model model) {

        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        String selectedStrategy = resolveStrategy(strategy);
        try {
            populateFilterModel(model, courseId, questionBankId, authorId, selectedStrategy);

            Long validBankId = (Long) model.getAttribute(ControllerSettings.ATTR_SELECTED_QUESTION_BANK_ID);
            Long validAuthorId = (Long) model.getAttribute(ControllerSettings.ATTR_SELECTED_AUTHOR_ID);
            boolean scopeChanged = !Objects.equals(questionBankId, validBankId) || !Objects.equals(authorId, validAuthorId);
            questionBankId = validBankId;
            authorId = validAuthorId;
            if ("loadCascade".equals(action)) {
                // Just reload page with cascading filter data – already done by populateFilterModel
            } else if (courseId == null || model.getAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID) == null || scopeChanged) {
                model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, "Choose a valid course and update the available choices before running an action. No action was started.");
            } else if ("recompute".equals(action)) {
                handleRecomputeAction(courseId, selectedStrategy, questionBankId, authorId, model);
            } else if ("statistics".equals(action)) {
                handleStatisticsAction(courseId, questionBankId, authorId, model);
            } else if ("clear".equals(action)) {
                handleClearAction(courseId, questionBankId, authorId, model);
            }

            loadHistory(model, page, pageSize, courseId, questionBankId, authorId, selectedStrategy);
            return ControllerSettings.VIEW_DUPLICATE_RECOMPUTE;
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = translateError(e, ControllerSettings.MSG_ERROR_PROCESSING_ACTION_RETRY);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            if (error.code() == ApiErrorCode.AUTHENTICATION_REQUIRED) {
                sessionService.invalidateCurrentSession();
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            populateFilterModelDefaults(model, courseId, questionBankId, authorId, selectedStrategy);
            return ControllerSettings.VIEW_DUPLICATE_RECOMPUTE;
        }
    }

    /**
     * Loads the dependent recompute scope options without submitting the action form.
     * This lets users select the whole scope and algorithm before they start recomputing.
     */
    @GetMapping("/filter-options")
    @ResponseBody
    public RecomputeFilterOptions loadRecomputeFilterOptions(
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) Long questionBankId) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session expired");
        }

        List<QuestionBankOptionDto> questionBanks = courseId == null
                ? List.of()
                : loadQuestionBanksForCourse(courseId);
        boolean validBank = questionBanks.stream().anyMatch(bank -> Objects.equals(bank.getId(), questionBankId));
        List<AuthorDto> authors = !validBank
                ? List.of()
                : loadAuthorsForQuestionBank(questionBankId, courseId);
        return new RecomputeFilterOptions(questionBanks, authors);
    }

    public record RecomputeFilterOptions(List<QuestionBankOptionDto> questionBanks, List<AuthorDto> authors) { }

    /**
     * Saves a recompute result to history. Successful recomputes are saved automatically;
     * this endpoint remains available for compatibility with existing callers.
     */
    @PostMapping("/history/save")
    public String saveToHistory(
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) String courseName,
            @RequestParam(required = false) Long questionBankId,
            @RequestParam(required = false) Long authorId,
            @RequestParam(ControllerSettings.PARAM_STRATEGY) String strategy,
            @RequestParam(defaultValue = "0") int totalQuestions,
            @RequestParam(defaultValue = "0") int multichoiceQuestions,
            @RequestParam(defaultValue = "0") int truefalseQuestions,
            @RequestParam(defaultValue = "0") int duplicateLinksRemoved,
            @RequestParam(defaultValue = "0") int duplicateErrorsRemoved,
            @RequestParam(defaultValue = "0") int duplicateErrorsCreated,
            @RequestParam(required = false) String startedAt,
            @RequestParam(required = false) String endedAt,
            @RequestParam(defaultValue = "0") long durationMs,
            @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
            @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
            RedirectAttributes redirectAttributes) {

        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        try {
            DuplicateRecomputeHistoryDto dto = new DuplicateRecomputeHistoryDto();
            dto.setCourseId(courseId);
            dto.setCourseName(courseName);
            dto.setQuestionBankId(questionBankId);
            dto.setAuthorId(authorId);
            dto.setStrategy(strategy);
            dto.setTotalQuestions(totalQuestions);
            dto.setMultichoiceQuestions(multichoiceQuestions);
            dto.setTruefalseQuestions(truefalseQuestions);
            dto.setDuplicateLinksRemoved(duplicateLinksRemoved);
            dto.setDuplicateErrorsRemoved(duplicateErrorsRemoved);
            dto.setDuplicateErrorsCreated(duplicateErrorsCreated);
            dto.setDurationMs(durationMs);

            saveRecomputeHistory(dto);

            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_RECOMPUTE_SAVE_HISTORY_SUCCESS);
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = translateError(e, ControllerSettings.MSG_RECOMPUTE_SAVE_HISTORY_FAILED);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            if (error.code() == ApiErrorCode.AUTHENTICATION_REQUIRED) {
                sessionService.invalidateCurrentSession();
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
        }

        UriComponentsBuilder builder = UriComponentsBuilder.fromPath(ControllerSettings.PATH_DUPLICATE_MANAGEMENT);
        if (courseId != null) builder.queryParam(ControllerSettings.ATTR_COURSE_ID, courseId);
        if (questionBankId != null) builder.queryParam(ControllerSettings.ATTR_QUESTION_BANK_ID, questionBankId);
        if (authorId != null) builder.queryParam(ControllerSettings.ATTR_AUTHOR_ID, authorId);
        builder.queryParam("strategy", resolveStrategy(strategy));
        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        builder.queryParam(ControllerSettings.ATTR_PAGE_NUMBER, pagination.page());
        builder.queryParam(ControllerSettings.ATTR_PAGE_SIZE, pagination.pageSize());
        return "redirect:" + builder.toUriString();
    }

    /**
     * Deletes a recompute history entry by ID.
     */
    @PostMapping("/history/{id}/delete")
    public String deleteHistoryEntry(
            @PathVariable(ControllerSettings.PATH_ID) Long id,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) Long questionBankId,
            @RequestParam(required = false) Long authorId,
            @RequestParam(required = false) String strategy,
            @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
            @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
            RedirectAttributes redirectAttributes) {

        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        try {
            HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
            String endpoint = getCoursesApiBaseUrl() + ControllerSettings.API_COURSES_RECOMPUTE_HISTORY_SUFFIX + "/" + id;
            businessApiClient.exchange(endpoint, HttpMethod.DELETE, entity, Void.class);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_HISTORY_ENTRY_DELETED_SUCCESS);
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = translateError(e, ControllerSettings.MSG_HISTORY_ENTRY_DELETE_FAILED);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            if (error.code() == ApiErrorCode.AUTHENTICATION_REQUIRED) {
                sessionService.invalidateCurrentSession();
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
        }

        UriComponentsBuilder builder = UriComponentsBuilder.fromPath(ControllerSettings.PATH_DUPLICATE_MANAGEMENT);
        if (courseId != null) builder.queryParam(ControllerSettings.ATTR_COURSE_ID, courseId);
        if (questionBankId != null) builder.queryParam(ControllerSettings.ATTR_QUESTION_BANK_ID, questionBankId);
        if (authorId != null) builder.queryParam(ControllerSettings.ATTR_AUTHOR_ID, authorId);
        if (strategy != null) builder.queryParam("strategy", resolveStrategy(strategy));
        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        builder.queryParam(ControllerSettings.ATTR_PAGE_NUMBER, pagination.page());
        builder.queryParam(ControllerSettings.ATTR_PAGE_SIZE, pagination.pageSize());
        return "redirect:" + builder.toUriString();
    }

    // ---- Filter model population ----

    private void populateFilterModel(Model model, Long courseId, Long questionBankId, Long authorId, String strategy) {
        List<CourseDto> courses = loadCourses();
        Long selectedCourse = courses.stream().anyMatch(course -> Objects.equals(course.getId(), courseId)) ? courseId : null;
        model.addAttribute(ControllerSettings.ATTR_COURSES, courses);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, selectedCourse);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_STRATEGY, resolveStrategy(strategy));
        model.addAttribute(ControllerSettings.ATTR_AVAILABLE_STRATEGIES, DuplicateComparisonStrategy.values());

        List<QuestionBankOptionDto> questionBanks = new ArrayList<>();
        if (selectedCourse != null) {
            questionBanks = loadQuestionBanksForCourse(selectedCourse);
        }
        Long selectedBank = questionBanks.stream().anyMatch(bank -> Objects.equals(bank.getId(), questionBankId)) ? questionBankId : null;
        model.addAttribute(ControllerSettings.ATTR_QUESTION_BANKS, questionBanks);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_QUESTION_BANK_ID, selectedBank);

        List<AuthorDto> authors = new ArrayList<>();
        if (selectedBank != null) {
            authors = loadAuthorsForQuestionBank(selectedBank, selectedCourse);
        }
        Long selectedAuthor = authors.stream().anyMatch(author -> Objects.equals(author.getId(), authorId)) ? authorId : null;
        model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_AUTHORS, authors);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_AUTHOR_ID, selectedAuthor);
    }

    private void populateFilterModelDefaults(Model model, Long courseId, Long questionBankId, Long authorId,
                                             String strategy) {
        model.addAttribute(ControllerSettings.ATTR_COURSES, List.of());
        model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, courseId);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_STRATEGY, resolveStrategy(strategy));
        model.addAttribute(ControllerSettings.ATTR_AVAILABLE_STRATEGIES, DuplicateComparisonStrategy.values());
        model.addAttribute(ControllerSettings.ATTR_QUESTION_BANKS, List.of());
        model.addAttribute(ControllerSettings.ATTR_SELECTED_QUESTION_BANK_ID, questionBankId);
        model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_AUTHORS, List.of());
        model.addAttribute(ControllerSettings.ATTR_SELECTED_AUTHOR_ID, authorId);
    }

    private String resolveStrategy(String requestedStrategy) {
        if (requestedStrategy == null || requestedStrategy.isBlank()) {
            return DuplicateComparisonStrategy.STRING_EQUALITY.getAlgorithmName();
        }
        return Arrays.stream(DuplicateComparisonStrategy.values())
                .map(DuplicateComparisonStrategy::getAlgorithmName)
                .filter(requestedStrategy::equals)
                .findFirst()
                .orElse(DuplicateComparisonStrategy.STRING_EQUALITY.getAlgorithmName());
    }

    private void loadHistory(Model model, Integer page, Integer pageSize, Long courseId, Long questionBankId, Long authorId,
                             String strategy) {
        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        try {
            HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
            String endpoint = getCoursesApiBaseUrl() + ControllerSettings.API_COURSES_RECOMPUTE_HISTORY_SUFFIX;
            ResponseEntity<DuplicateRecomputeHistoryDto[]> response = businessApiClient.exchange(
                    endpoint, HttpMethod.GET, entity, DuplicateRecomputeHistoryDto[].class);
            DuplicateRecomputeHistoryDto[] arr = response.getBody();
            List<DuplicateRecomputeHistoryDto> history = arr != null ? Arrays.asList(arr) : List.of();
            PaginationResult<DuplicateRecomputeHistoryDto> pageResult = PaginationSupport.paginate(history, pagination);
            model.addAttribute(ControllerSettings.ATTR_RECOMPUTE_HISTORY, pageResult.items());
            addHistoryPagination(model, pageResult, courseId, questionBankId, authorId, strategy);
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = translateError(e, ControllerSettings.MSG_ERROR_LOADING_PAGE_RETRY);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            model.addAttribute(ControllerSettings.ATTR_RECOMPUTE_HISTORY, List.of());
            addHistoryPagination(model, PaginationSupport.paginate(List.of(), pagination), courseId, questionBankId,
                    authorId, strategy);
        }
    }

    private void addHistoryPagination(Model model, PaginationResult<?> pageResult, Long courseId, Long questionBankId,
                                     Long authorId, String strategy) {
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put(ControllerSettings.ATTR_COURSE_ID, courseId);
        filters.put(ControllerSettings.ATTR_QUESTION_BANK_ID, questionBankId);
        filters.put(ControllerSettings.ATTR_AUTHOR_ID, authorId);
        filters.put("strategy", strategy);
        model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, pageResult.page());
        model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, pageResult.pageSize());
        model.addAttribute(ControllerSettings.ATTR_TOTAL_PAGES, pageResult.totalPages());
        model.addAttribute(ControllerSettings.ATTR_TOTAL_ELEMENTS, pageResult.totalElements());
        model.addAttribute(ControllerSettings.ATTR_PAGINATION, PaginationView.of(
                ControllerSettings.PATH_DUPLICATE_MANAGEMENT,
                pageResult.page(), pageResult.pageSize(), pageResult.totalPages(), pageResult.totalElements(), filters));
    }

    // ---- Action handlers ----

    private void handleRecomputeAction(Long courseId, String strategy, Long questionBankId, Long authorId, Model model) {
        log.atInfo().addArgument(courseId).addArgument(questionBankId).addArgument(authorId).addArgument(strategy)
                .log("Starting duplicate recompute for courseId='{}', qbId={}, authorId={} with strategy '{}'");
        try {
            HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
            UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(getCoursesApiBaseUrl())
                    .path(ControllerSettings.API_COURSES_RECOMPUTE_WITH_STRATEGY_SUFFIX)
                    .queryParam("strategy", strategy);
            appendScopeParams(builder, courseId, questionBankId, authorId);
            String endpoint = builder.toUriString();

            ResponseEntity<CourseDuplicateRecomputeResultDto> response = businessApiClient.exchange(endpoint, HttpMethod.POST, entity, CourseDuplicateRecomputeResultDto.class);
            CourseDuplicateRecomputeResultDto result = response.getBody();

            if (result != null) {
                model.addAttribute(ControllerSettings.ATTR_RECOMPUTE_RESULT, result);
                model.addAttribute(ControllerSettings.ATTR_PENDING_STRATEGY, strategy);
                model.addAttribute(ControllerSettings.ATTR_PENDING_COURSE_ID, courseId);
                model.addAttribute(ControllerSettings.ATTR_PENDING_QUESTION_BANK_ID, questionBankId);
                model.addAttribute(ControllerSettings.ATTR_PENDING_AUTHOR_ID, authorId);
                try {
                    saveRecomputeResultToHistory(result, courseId, questionBankId, authorId, strategy);
                    model.addAttribute(ControllerSettings.ATTR_HISTORY_SAVED, true);
                    model.addAttribute(ControllerSettings.ATTR_MESSAGE,
                            "Recompute completed and saved to history. " + buildRecomputeMessage(result));
                } catch (Exception historyException) {
                    model.addAttribute(ControllerSettings.ATTR_HISTORY_SAVED, false);
                    ApiErrorTranslator.UiError error = translateError(
                            historyException, ControllerSettings.MSG_RECOMPUTE_SAVE_HISTORY_FAILED);
                    model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE,
                            "Recompute completed, but its history entry could not be saved. " + error.message());
                    if (error.code() == ApiErrorCode.AUTHENTICATION_REQUIRED) {
                        sessionService.invalidateCurrentSession();
                    }
                }
            } else {
                model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_FAILED_RECOMPUTE_DUPLICATES);
            }
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = translateError(e, ControllerSettings.MSG_ERROR_PROCESSING_ACTION_RETRY);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
        }
    }

    private void handleStatisticsAction(Long courseId, Long questionBankId, Long authorId, Model model) {
        log.atInfo().addArgument(courseId).addArgument(questionBankId).addArgument(authorId)
                .log("Fetching duplicate statistics for courseId='{}', qbId={}, authorId={}");
        try {
            HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
            UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(getCoursesApiBaseUrl())
                    .path(ControllerSettings.API_COURSES_DUPLICATE_STATISTICS_SUFFIX);
            appendScopeParams(builder, courseId, questionBankId, authorId);
            String endpoint = builder.toUriString();

            ResponseEntity<DuplicateStatisticsDto> response = businessApiClient.exchange(endpoint, HttpMethod.GET, entity, DuplicateStatisticsDto.class);
            DuplicateStatisticsDto statistics = response.getBody();

            if (statistics != null) {
                model.addAttribute(ControllerSettings.ATTR_STATISTICS, statistics);
                model.addAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_STATISTICS_RETRIEVED_FOR_PREFIX + resolveScopeLabel(courseId, questionBankId, authorId));
            } else {
                model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_FAILED_RETRIEVE_STATISTICS);
            }
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = translateError(e, ControllerSettings.MSG_ERROR_RETRIEVING_STATISTICS);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
        }
    }

    private void handleClearAction(Long courseId, Long questionBankId, Long authorId, Model model) {
        log.atInfo().addArgument(courseId).addArgument(questionBankId).addArgument(authorId)
                .log("Clearing duplicate links for courseId='{}', qbId={}, authorId={}");
        try {
            HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
            UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(getCoursesApiBaseUrl())
                    .path(ControllerSettings.API_COURSES_CLEAR_DUPLICATES_SUFFIX);
            appendScopeParams(builder, courseId, questionBankId, authorId);
            String endpoint = builder.toUriString();

            ResponseEntity<Integer> response = businessApiClient.exchange(endpoint, HttpMethod.POST, entity, Integer.class);
            Integer clearedCount = response.getBody();

            if (clearedCount != null && clearedCount >= 0) {
                model.addAttribute(ControllerSettings.ATTR_CLEAR_RESULT, clearedCount);
                model.addAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_SUCCESS_CLEARED_PREFIX + clearedCount + ControllerSettings.MSG_DUPLICATE_LINKS_FOR_PREFIX + resolveScopeLabel(courseId, questionBankId, authorId));
            } else {
                model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_FAILED_CLEAR_DUPLICATES);
            }
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = translateError(e, ControllerSettings.MSG_ERROR_CLEARING_DUPLICATES);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
        }
    }

    // ---- Helper methods ----

    private void appendScopeParams(UriComponentsBuilder builder, Long courseId, Long questionBankId, Long authorId) {
        if (questionBankId != null) {
            builder.queryParam(ControllerSettings.ATTR_QUESTION_BANK_ID, questionBankId);
        }
        if (authorId != null) {
            builder.queryParam(ControllerSettings.ATTR_AUTHOR_ID, authorId);
        }
        if (questionBankId == null && courseId != null) {
            builder.queryParam(ControllerSettings.ATTR_COURSE_ID, courseId);
        }
    }

    private void saveRecomputeResultToHistory(CourseDuplicateRecomputeResultDto result, Long courseId,
                                               Long questionBankId, Long authorId, String strategy) {
        DuplicateRecomputeHistoryDto history = new DuplicateRecomputeHistoryDto();
        history.setCourseId(result.getCourseId() != null ? result.getCourseId() : courseId);
        history.setCourseName(result.getCourseName());
        history.setQuestionBankId(questionBankId);
        history.setAuthorId(authorId);
        history.setStrategy(strategy);
        history.setTotalQuestions(result.getTotalQuestions());
        history.setMultichoiceQuestions(result.getMultichoiceQuestions());
        history.setTruefalseQuestions(result.getTruefalseQuestions());
        history.setDuplicateLinksRemoved(result.getDuplicateLinksRemoved());
        history.setDuplicateErrorsRemoved(result.getDuplicateErrorsRemoved());
        history.setDuplicateErrorsCreated(result.getDuplicateErrorsCreated());
        history.setStartedAt(result.getStartedAt());
        history.setEndedAt(result.getEndedAt());
        history.setDurationMs(result.getDurationMs());
        saveRecomputeHistory(history);
    }

    private void saveRecomputeHistory(DuplicateRecomputeHistoryDto history) {
        HttpEntity<DuplicateRecomputeHistoryDto> entity = sessionService.createAuthorizedRequest(history);
        String endpoint = getCoursesApiBaseUrl() + ControllerSettings.API_COURSES_RECOMPUTE_HISTORY_SUFFIX;
        businessApiClient.exchange(endpoint, HttpMethod.POST, entity, DuplicateRecomputeHistoryDto.class);
    }

    private String resolveScopeLabel(Long courseId, Long questionBankId, Long authorId) {
        if (authorId != null && questionBankId != null) {
            return "author #" + authorId + " in question bank #" + questionBankId;
        } else if (questionBankId != null) {
            return "question bank #" + questionBankId;
        } else {
            return "course #" + courseId;
        }
    }

    private String buildRecomputeMessage(CourseDuplicateRecomputeResultDto result) {
        return "Recompute started: " + result.getStartedAt() + " | finished: " + result.getEndedAt() +
                " | duration: " + result.getDurationMs() + " ms | MC: " + result.getMultichoiceQuestions() +
                " | TF: " + result.getTruefalseQuestions() + " | links removed: " + result.getDuplicateLinksRemoved() +
                " | duplicate errors removed: " + result.getDuplicateErrorsRemoved() +
                " | duplicate errors created: " + result.getDuplicateErrorsCreated();
    }

    private List<CourseDto> loadCourses() {
        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        ResponseEntity<CourseDto[]> response = businessApiClient.exchange(
                getCoursesApiBaseUrl(),
                HttpMethod.GET,
                entity,
                CourseDto[].class
        );
        CourseDto[] courseDtos = response.getBody();
        if (courseDtos == null) return List.of();

        return Arrays.stream(courseDtos)
                .filter(course -> course.getId() != null)
                .distinct()
                .sorted((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(
                        a.getCourse() != null ? a.getCourse() : "",
                        b.getCourse() != null ? b.getCourse() : ""
                ))
                .toList();
    }


    private List<QuestionBankOptionDto> loadQuestionBanksForCourse(Long courseId) {
        String endpoint = apiBaseUrl.trim().replaceAll("/$", "") + ControllerSettings.API_QUESTION_BANKS_FILTER;
        List<QuestionBankOptionDto> questionBanks = new ArrayList<>();
        int page = 1;
        int totalPages = 1;
        do {
            HttpEntity<QuestionBankFilterRequestDto> entity = sessionService.createAuthorizedRequest(
                    buildQbFilterInput(courseId, page));
            ResponseEntity<QuestionBankFilterResponseDto> response = businessApiClient.exchange(
                    endpoint, HttpMethod.POST, entity, QuestionBankFilterResponseDto.class);
            QuestionBankFilterResponseDto result = response.getBody();
            if (result == null || result.getQuestionBanks() == null) {
                throw new IllegalStateException("Question bank filter API returned an incomplete response");
            }
            questionBanks.addAll(result.getQuestionBanks().stream()
                    .map(qb -> new QuestionBankOptionDto(qb.getId(), qb.getName(), qb.getCourse()))
                    .toList());
            totalPages = Math.max(page, result.getTotalPages() == null ? page : result.getTotalPages());
            page++;
        }
        while (page <= totalPages);

        return questionBanks.stream()
                .sorted((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(
                        a.getName() != null ? a.getName() : "",
                        b.getName() != null ? b.getName() : ""))
                .toList();
    }

    private QuestionBankFilterRequestDto buildQbFilterInput(Long courseId, int page) {
        QuestionBankFilterRequestDto input = new QuestionBankFilterRequestDto();
        if (courseId != null) {
            input.setCourseId(courseId);
        }
        input.setPage(page);
        input.setPageSize(ControllerSettings.MAX_PAGE_SIZE);
        return input;
    }

    private List<AuthorDto> loadAuthorsForQuestionBank(Long questionBankId, Long courseId) {
        String endpoint = apiBaseUrl.trim().replaceAll("/$", "") + ControllerSettings.API_AUTHORS_FILTER;
        List<AuthorDto> authors = new ArrayList<>();
        int page = 1;
        int totalPages = 1;
        do {
            AuthorFilterRequestDto filterInput = new AuthorFilterRequestDto();
            filterInput.setQuestionBankId(questionBankId);
            filterInput.setCourseId(courseId);
            filterInput.setPage(page);
            filterInput.setPageSize(ControllerSettings.MAX_PAGE_SIZE);

            HttpEntity<AuthorFilterRequestDto> entity = sessionService.createAuthorizedRequest(filterInput);
            ResponseEntity<AuthorFilterResponseDto> response = businessApiClient.exchange(
                    endpoint, HttpMethod.POST, entity, AuthorFilterResponseDto.class);
            AuthorFilterResponseDto result = response.getBody();
            if (result == null || result.getAuthors() == null) {
                throw new IllegalStateException("Author filter API returned an incomplete response");
            }
            authors.addAll(result.getAuthors());
            totalPages = Math.max(page, result.getTotalPages() == null ? page : result.getTotalPages());
            page++;
        }
        while (page <= totalPages);

        return authors.stream()
                .filter(a -> a.getId() != null)
                .sorted((a, b) -> {
                    String na = a.getName() != null ? a.getName() : "";
                    String nb = b.getName() != null ? b.getName() : "";
                    return String.CASE_INSENSITIVE_ORDER.compare(na, nb);
                })
                .toList();
    }

    private String getCoursesApiBaseUrl() {
        String baseUrl = apiBaseUrl != null ? apiBaseUrl.trim() : "";
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }

        String coursePath = ControllerSettings.API_COURSES;
        if (coursePath.endsWith("/")) {
            coursePath = coursePath.substring(0, coursePath.length() - 1);
        }

        return baseUrl + coursePath;
    }

    private ApiErrorTranslator.UiError translateError(Throwable failure, String fallbackMessage) {
        ApiErrorTranslator.UiError error = errorTranslator.translate(failure, fallbackMessage);
        log.atError().setCause(failure).addArgument(error.code()).log("Duplicate management request failed; code={}");
        return error;
    }
}
