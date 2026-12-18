package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.dto.CourseDto;
import com.unitbv.myquiz.api.dto.QuestionBankDto;
import com.unitbv.myquiz.api.dto.QuestionBankExportDto;
import com.unitbv.myquiz.api.dto.QuestionBankExportAuthorSectionDto;
import com.unitbv.myquiz.api.dto.QuestionBankFilterRequestDto;
import com.unitbv.myquiz.api.dto.QuestionBankFilterResponseDto;
import com.unitbv.myquiz.api.dto.QuestionBankStatisticsDto;
import com.unitbv.myquiz.api.dto.QuestionBankUpsertDto;
import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.api.util.PaginationParams;
import com.unitbv.myquiz.api.util.PaginationResult;
import com.unitbv.myquiz.api.util.PaginationSupport;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.service.BusinessApiClient;
import com.unitbv.myquiz.thy.service.SessionService;
import com.unitbv.myquiz.thy.pagination.PaginationView;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Thymeleaf controller for QuestionBank management operations.
 * Handles QuestionBank listing, filtering, viewing details, and exporting QuestionBank data.
 * Provides server-side rendering for QuestionBank-related pages.
 */
@Controller
@RequestMapping({"/question-banks"})
public class ThyQuestionBankController {
    private static final Logger log = LoggerFactory.getLogger(ThyQuestionBankController.class);

    private final BusinessApiClient businessApiClient;
    private final SessionService sessionService;
    private final ApiErrorTranslator errorTranslator;

    @Value("${MYQUIZ_API_BASE_URL}")
    private String apiBaseUrl;

    @Autowired
    public ThyQuestionBankController(BusinessApiClient businessApiClient, SessionService sessionService,
                                    ApiErrorTranslator errorTranslator) {
        this.businessApiClient = businessApiClient;
        this.sessionService = sessionService;
        this.errorTranslator = errorTranslator;
    }

    /**
     * Helper method to fetch all courses from the API for dropdown population
     */
    private List<CourseDto> fetchCoursesFromAPI() {
        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        // Remove trailing slash from API_COURSES constant for proper URL construction
        String coursesUrl = apiBaseUrl + "/courses";
        ResponseEntity<List<CourseDto>> coursesResponse = businessApiClient.exchange(
                coursesUrl, HttpMethod.GET, entity, new ParameterizedTypeReference<>() {
                }
        );
        List<CourseDto> courses = coursesResponse.getBody();
        if (courses == null) {
            throw new IllegalStateException("Courses API returned an empty response body");
        }
        return courses;
    }

    private String renderQuestionBankList(Model model, Integer page, Integer pageSize, Long courseId) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_FILTER, new QuestionBankFilterResponseDto());
            return redirect;
        }

        Object loggedInUser = sessionService.getLoggedInUser();
        String endpoint = apiBaseUrl + ControllerSettings.API_QUESTION_BANKS_FILTER;
        log.atDebug().addArgument(apiBaseUrl).addArgument(endpoint).log("[ThyQuestionBankController] Using apiBaseUrl='{}', resolved endpoint='{}'");

        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        int safePage = pagination.page();
        int safePageSize = pagination.pageSize();

        QuestionBankFilterRequestDto filterInput = new QuestionBankFilterRequestDto();
        filterInput.setPage(safePage);
        filterInput.setPageSize(safePageSize);
        filterInput.setCourseId(courseId);

        HttpEntity<QuestionBankFilterRequestDto> entity = sessionService.createAuthorizedRequest(filterInput);

        try {
            ResponseEntity<QuestionBankFilterResponseDto> response = businessApiClient.exchange(endpoint, HttpMethod.POST, entity, QuestionBankFilterResponseDto.class);
            QuestionBankFilterResponseDto result = response.getBody();
            if (result == null) result = new QuestionBankFilterResponseDto();

            // Courses are now included in the QuestionBankFilterResponseDto response from the backend
            List<CourseDto> courses = result.getCourses();
            if (courses == null) courses = new ArrayList<>();

            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_FILTER, result);
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, loggedInUser);
            model.addAttribute(ControllerSettings.ATTR_JWT_TOKEN_PRESENT, true);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, courseId);
            model.addAttribute(ControllerSettings.ATTR_COURSES, courses);
            addPaginationModel(model, result, safePage, safePageSize, courseId);
            return ControllerSettings.VIEW_QUESTION_BANK_LIST;
        } catch (HttpClientErrorException.Unauthorized e) {
            log.atError().addArgument(endpoint).log("[TheQuestionBankController] 401 Unauthorized when calling {}: Token may be invalid or expired");
            sessionService.invalidateCurrentSession();
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_FILTER, new QuestionBankFilterResponseDto());
            model.addAttribute(ControllerSettings.ATTR_ERROR_MSG,
                    errorTranslator.translate(e, ControllerSettings.MSG_SESSION_EXPIRED_LOGIN_AGAIN).message());
            return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
        } catch (HttpClientErrorException.Forbidden e) {
            log.atError().addArgument(endpoint).log("[TheQuestionBankController] 403 Forbidden when calling {}: Token may be invalid or expired");
            sessionService.invalidateCurrentSession();
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_FILTER, new QuestionBankFilterResponseDto());
            model.addAttribute(ControllerSettings.ATTR_ERROR_MSG,
                    errorTranslator.translate(e, ControllerSettings.MSG_SESSION_EXPIRED_LOGIN_AGAIN).message());
            return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
        } catch (HttpClientErrorException.BadRequest e) {
            log.atWarn().addArgument(endpoint).setCause(e).log("[TheQuestionBankController] 400 Bad Request when calling {}. Retrying with safe default filter.");
            try {
                QuestionBankFilterRequestDto defaultFilter = new QuestionBankFilterRequestDto();
                PaginationParams defaultPagination = PaginationSupport.normalize(null, null);
                defaultFilter.setPage(defaultPagination.page());
                defaultFilter.setPageSize(defaultPagination.pageSize());
                defaultFilter.setCourseId(null);

                HttpEntity<QuestionBankFilterRequestDto> defaultEntity = sessionService.createAuthorizedRequest(defaultFilter);
                ResponseEntity<QuestionBankFilterResponseDto> retryResponse = businessApiClient.exchange(endpoint, HttpMethod.POST, defaultEntity, QuestionBankFilterResponseDto.class);
                QuestionBankFilterResponseDto retryResult = retryResponse.getBody();
                if (retryResult == null) {
                    retryResult = new QuestionBankFilterResponseDto();
                }

                List<CourseDto> courses = retryResult.getCourses();
                if (courses == null) {
                    courses = fetchCoursesFromAPI();
                }

                model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_FILTER, retryResult);
                model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, loggedInUser);
                model.addAttribute(ControllerSettings.ATTR_JWT_TOKEN_PRESENT, true);
                model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, null);
                model.addAttribute(ControllerSettings.ATTR_COURSES, courses != null ? courses : new ArrayList<>());
                addPaginationModel(model, retryResult, defaultPagination.page(), defaultPagination.pageSize(), null);
                return ControllerSettings.VIEW_QUESTION_BANK_LIST;
            } catch (Exception retryEx) {
                ApiErrorTranslator.UiError error = errorTranslator.translate(retryEx, ControllerSettings.MSG_COULD_NOT_LOAD_QUESTION_BANKS);
                log.atError().setCause(retryEx).addArgument(endpoint).addArgument(error.code())
                        .log("[TheQuestionBankController] Retry with safe default filter failed for endpoint {}; code={}");
                return renderQuestionBankListFailure(model, loggedInUser, courseId,
                        safePage, safePageSize, error);
            }
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_COULD_NOT_LOAD_QUESTION_BANKS);
            log.atError().setCause(e).addArgument(endpoint).addArgument(error.code())
                    .log("[TheQuestionBankController] Failed to fetch filtered questionBanks from {}; code={}");
            return renderQuestionBankListFailure(model, loggedInUser, courseId,
                    safePage, safePageSize, error);
        }

    }

    private String renderQuestionBankListFailure(Model model, Object loggedInUser, Long courseId,
                                                 int page, int pageSize,
                                                 ApiErrorTranslator.UiError error) {
        model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_FILTER, new QuestionBankFilterResponseDto());
        model.addAttribute(ControllerSettings.ATTR_ERROR_MSG, error.message());
        model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, loggedInUser);
        model.addAttribute(ControllerSettings.ATTR_JWT_TOKEN_PRESENT, true);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, courseId);
        model.addAttribute(ControllerSettings.ATTR_COURSES, List.of());
        addPaginationModel(model, null, page, pageSize, courseId);
        return ControllerSettings.VIEW_QUESTION_BANK_LIST;
    }

    private void addPaginationModel(Model model, QuestionBankFilterResponseDto result, int page, int pageSize, Long courseId) {
        int currentPage = result != null && result.getPage() != null ? result.getPage() : page;
        int effectivePageSize = result != null && result.getPageSize() != null ? result.getPageSize() : pageSize;
        int totalPages = result != null && result.getTotalPages() != null ? result.getTotalPages() : 0;
        long totalElements = result != null && result.getTotalElements() != null ? result.getTotalElements() : 0L;
        model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, currentPage);
        model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, effectivePageSize);
        model.addAttribute(ControllerSettings.ATTR_TOTAL_PAGES, totalPages);
        model.addAttribute(ControllerSettings.ATTR_TOTAL_ELEMENTS, totalElements);
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("courseId", courseId);
        model.addAttribute(ControllerSettings.ATTR_PAGINATION,
                PaginationView.of("/question-banks", currentPage, effectivePageSize, totalPages, totalElements, filters));
    }

    @GetMapping({"/", ""})
    public String listAllQuestionBanks(@RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                                       @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
                                       @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) Long courseId, Model model) {
        return renderQuestionBankList(model, page, pageSize, courseId);
    }

    @GetMapping("/course/id/{courseId}")
    public String getQuestionBanksByCourseId(@PathVariable(ControllerSettings.PATH_COURSE_ID) Long courseId, @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                                             @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize, Model model) {
        return renderQuestionBankList(model, page, pageSize, courseId);
    }

    @GetMapping("/course/name/{courseName}")
    public String getQuestionBanksByCourseName(@PathVariable(ControllerSettings.PATH_COURSE_NAME) String courseName,
                                               @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                                               @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
                                               Model model) {
        try {
            Long resolvedCourseId = fetchCoursesFromAPI().stream()
                    .filter(c -> c.getId() != null && c.getCourse() != null && c.getCourse().trim().equalsIgnoreCase(courseName != null ? courseName.trim() : ""))
                    .map(CourseDto::getId)
                    .findFirst()
                    .orElse(null);

            if (resolvedCourseId == null && courseName != null && !courseName.isBlank()) {
                model.addAttribute(ControllerSettings.ATTR_ERROR_MSG, ControllerSettings.MSG_COURSE_NOT_FOUND_SHOWING_ALL_PREFIX + courseName + ControllerSettings.MSG_COURSE_NOT_FOUND_SHOWING_ALL_SUFFIX);
            }
            return renderQuestionBankList(model, page, pageSize, resolvedCourseId);
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(
                    e, ControllerSettings.MSG_COULD_NOT_LOAD_QUESTION_BANKS);
            log.atError().setCause(e).addArgument(error.code())
                    .log("Failed to resolve course name for question bank filter; code={}");
            model.addAttribute(ControllerSettings.ATTR_ERROR_MSG, error.message());
            if (error.code() == com.unitbv.myquiz.error.contract.ApiErrorCode.AUTHENTICATION_REQUIRED) {
                sessionService.invalidateCurrentSession();
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
            return renderQuestionBankListFailure(model, sessionService.getLoggedInUser(), null,
                    pagination.page(), pagination.pageSize(), error);
        }
    }

    @GetMapping("/{id}")
    public String getQuestionBankById(@PathVariable(ControllerSettings.PATH_ID) Long id, @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                                      @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
                                      @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) Long courseId, Model model, RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        String questionBankUrl = apiBaseUrl + ControllerSettings.API_QUESTION_BANKS_SLASH + id;
        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        try {
            ResponseEntity<QuestionBankDto> response = businessApiClient.exchange(questionBankUrl, HttpMethod.GET, entity, QuestionBankDto.class);
            QuestionBankDto questionBankDto = response.getBody();
            if (questionBankDto == null || questionBankDto.getId() == null) {
                log.atWarn().addArgument(id).addArgument(questionBankUrl).log("QuestionBank details payload missing for id {} from {}");
                redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG, ControllerSettings.MSG_QUESTION_BANK_DETAILS_UNAVAILABLE);
                return ControllerSettings.VIEW_REDIRECT_QUESTION_BANK;
            }
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK, questionBankDto);
            model.addAttribute(ControllerSettings.ATTR_BACK_TO_QUESTION_BANK_URL,
                    buildQuestionBankListBackUrl(pagination.page(), pagination.pageSize(), courseId));
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());
            return ControllerSettings.VIEW_QUESTION_BANK_DETAILS;
        } catch (HttpClientErrorException.NotFound e) {
            log.atWarn().addArgument(id).log("QuestionBank with id {} not found (404)");
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG,
                    errorTranslator.translate(e, ControllerSettings.MSG_QUESTION_BANK_NOT_FOUND_DELETED).message());
            return ControllerSettings.VIEW_REDIRECT_QUESTION_BANK;
        } catch (HttpClientErrorException.Forbidden e) {
            log.atError().addArgument(id).log("Access forbidden to questionBank with id {} (403)");
            sessionService.invalidateCurrentSession();
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG,
                    errorTranslator.translate(e, ControllerSettings.MSG_SESSION_EXPIRED_LOGIN_AGAIN).message());
            return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_QUESTION_BANK_LOAD_FAILED);
            log.atError().setCause(e).addArgument(id).addArgument(error.code()).log("Failed to fetch questionBank with id {}; code={}");
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG, error.message());
            return ControllerSettings.VIEW_REDIRECT_QUESTION_BANK;
        }
    }

    @GetMapping("/{id}/extended")
    public String getQuestionBankExtendedById(@PathVariable(ControllerSettings.PATH_ID) Long id, @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                                               @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
                                               @RequestParam(value = ControllerSettings.PARAM_AUTHORS_PAGE, required = false) Integer authorsPage,
                                               @RequestParam(value = ControllerSettings.PARAM_MC_PAGE, required = false) Integer mcPage,
                                               @RequestParam(value = ControllerSettings.PARAM_TF_PAGE, required = false) Integer tfPage,
                                               @RequestParam(value = ControllerSettings.PARAM_ERRORS_PAGE, required = false) Integer errorsPage,
                                               @RequestParam(value = ControllerSettings.PARAM_DUPLICATES_PAGE, required = false) Integer duplicatesPage,
                                               @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) Long courseId, Model model, RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }

        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        String questionBankUrl = apiBaseUrl + ControllerSettings.API_QUESTION_BANKS_SLASH + id + "/extended";
        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        try {
            ResponseEntity<QuestionBankExportDto> response = businessApiClient.exchange(questionBankUrl, HttpMethod.GET, entity, QuestionBankExportDto.class);
            QuestionBankExportDto questionBankExtended = response.getBody();
            if (questionBankExtended == null || questionBankExtended.getQuestionBank() == null || questionBankExtended.getQuestionBank().getId() == null) {
                redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG, ControllerSettings.MSG_QUESTION_BANK_EXPORT_VIEW_UNAVAILABLE);
                return ControllerSettings.VIEW_REDIRECT_QUESTION_BANK;
            }
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_EXTENDED, questionBankExtended);
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK, questionBankExtended.getQuestionBank());
            addExtendedDetailsPagination(model, id, questionBankExtended.getAuthorSections(), pagination, courseId,
                    authorsPage, mcPage, tfPage, errorsPage, duplicatesPage);
            model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, pagination.page());
            model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, pagination.pageSize());
            model.addAttribute(ControllerSettings.ATTR_BACK_TO_QUESTION_BANK_URL,
                    buildQuestionBankListBackUrl(pagination.page(), pagination.pageSize(), courseId));
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());
            return ControllerSettings.VIEW_QUESTION_BANK_EXTENDED_DETAILS;
        } catch (HttpClientErrorException.NotFound e) {
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG,
                    errorTranslator.translate(e, ControllerSettings.MSG_QUESTION_BANK_NOT_FOUND_DELETED).message());
            return ControllerSettings.VIEW_REDIRECT_QUESTION_BANK;
        } catch (HttpClientErrorException.Forbidden | HttpClientErrorException.Unauthorized e) {
            sessionService.invalidateCurrentSession();
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG,
                    errorTranslator.translate(e, ControllerSettings.MSG_SESSION_EXPIRED_LOGIN_AGAIN).message());
            return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_COULD_NOT_LOAD_EXPORT_VIEW);
            log.atError().setCause(e).addArgument(id).addArgument(error.code()).log("Failed to fetch extended questionBank with id {}; code={}");
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG, error.message());
            return ControllerSettings.VIEW_REDIRECT_QUESTION_BANK;
        }
    }

    private void addExtendedDetailsPagination(Model model, Long questionBankId,
                                               List<QuestionBankExportAuthorSectionDto> allSections,
                                               PaginationParams parentPagination, Long courseId,
                                               Integer authorsPage, Integer mcPage, Integer tfPage,
                                               Integer errorsPage, Integer duplicatesPage) {
        List<QuestionBankExportAuthorSectionDto> sections = allSections != null ? allSections : List.of();
        PaginationResult<QuestionBankExportAuthorSectionDto> authorsResult = PaginationSupport.paginate(
                sections, authorsPage, parentPagination.pageSize());
        model.addAttribute(ControllerSettings.ATTR_AUTHOR_SECTIONS, authorsResult.items());

        Map<String, Object> authorFilters = new LinkedHashMap<>();
        authorFilters.put(ControllerSettings.ATTR_PAGE_NUMBER, parentPagination.page());
        authorFilters.put(ControllerSettings.ATTR_COURSE_ID, courseId);
        authorFilters.put("mcPage", mcPage);
        authorFilters.put("tfPage", tfPage);
        authorFilters.put("errorsPage", errorsPage);
        authorFilters.put("duplicatesPage", duplicatesPage);
        model.addAttribute(ControllerSettings.ATTR_AUTHOR_SECTIONS_PAGINATION, PaginationView.of(
                "/question-banks/" + questionBankId + "/extended", "authorsPage", ControllerSettings.ATTR_PAGE_SIZE,
                authorsResult.page(), authorsResult.pageSize(), authorsResult.totalPages(), authorsResult.totalElements(), authorFilters));

        Map<Long, PaginationView> mcPagination = new LinkedHashMap<>();
        Map<Long, PaginationView> tfPagination = new LinkedHashMap<>();
        Map<Long, PaginationView> errorPagination = new LinkedHashMap<>();
        Map<Long, PaginationView> duplicatePagination = new LinkedHashMap<>();
        Map<Long, Integer> mcTotals = new LinkedHashMap<>();
        Map<Long, Integer> tfTotals = new LinkedHashMap<>();
        Map<Long, Integer> errorTotals = new LinkedHashMap<>();
        Map<Long, Integer> duplicateTotals = new LinkedHashMap<>();
        for (QuestionBankExportAuthorSectionDto section : authorsResult.items()) {
            if (section == null || section.getAuthor() == null || section.getAuthor().getId() == null) {
                continue;
            }
            Long authorId = section.getAuthor().getId();
            mcTotals.put(authorId, section.getMultipleChoiceQuestions() != null ? section.getMultipleChoiceQuestions().size() : 0);
            tfTotals.put(authorId, section.getTrueFalseQuestions() != null ? section.getTrueFalseQuestions().size() : 0);
            errorTotals.put(authorId, section.getErrors() != null ? section.getErrors().size() : 0);
            duplicateTotals.put(authorId, section.getDuplicateQuestions() != null ? section.getDuplicateQuestions().size() : 0);
            PaginationResult<com.unitbv.myquiz.api.dto.QuestionDto> mcResult = PaginationSupport.paginate(
                    section.getMultipleChoiceQuestions(), mcPage, parentPagination.pageSize());
            PaginationResult<com.unitbv.myquiz.api.dto.QuestionDto> tfResult = PaginationSupport.paginate(
                    section.getTrueFalseQuestions(), tfPage, parentPagination.pageSize());
            PaginationResult<com.unitbv.myquiz.api.dto.QuestionErrorDto> errorResult = PaginationSupport.paginate(
                    section.getErrors(), errorsPage, parentPagination.pageSize());
            PaginationResult<com.unitbv.myquiz.api.dto.QuestionDuplicateDto> duplicateResult = PaginationSupport.paginate(
                    section.getDuplicateQuestions(), duplicatesPage, parentPagination.pageSize());

            section.setMultipleChoiceQuestions(mcResult.items());
            section.setTrueFalseQuestions(tfResult.items());
            section.setErrors(errorResult.items());
            section.setDuplicateQuestions(duplicateResult.items());

            mcPagination.put(authorId, buildExtendedPagination(questionBankId, authorId, "mcPage", parentPagination,
                    courseId, authorsPage, tfPage, errorsPage, duplicatesPage, mcResult));
            tfPagination.put(authorId, buildExtendedPagination(questionBankId, authorId, "tfPage", parentPagination,
                    courseId, authorsPage, mcPage, errorsPage, duplicatesPage, tfResult));
            errorPagination.put(authorId, buildExtendedPagination(questionBankId, authorId, "errorsPage", parentPagination,
                    courseId, authorsPage, mcPage, tfPage, duplicatesPage, errorResult));
            duplicatePagination.put(authorId, buildExtendedPagination(questionBankId, authorId, "duplicatesPage", parentPagination,
                    courseId, authorsPage, mcPage, tfPage, errorsPage, duplicateResult));
        }
        model.addAttribute(ControllerSettings.ATTR_EXTENDED_MC_PAGINATION, mcPagination);
        model.addAttribute(ControllerSettings.ATTR_EXTENDED_TF_PAGINATION, tfPagination);
        model.addAttribute(ControllerSettings.ATTR_EXTENDED_ERROR_PAGINATION, errorPagination);
        model.addAttribute(ControllerSettings.ATTR_EXTENDED_DUPLICATE_PAGINATION, duplicatePagination);
        model.addAttribute(ControllerSettings.ATTR_EXTENDED_MC_TOTALS, mcTotals);
        model.addAttribute(ControllerSettings.ATTR_EXTENDED_TF_TOTALS, tfTotals);
        model.addAttribute(ControllerSettings.ATTR_EXTENDED_ERROR_TOTALS, errorTotals);
        model.addAttribute(ControllerSettings.ATTR_EXTENDED_DUPLICATE_TOTALS, duplicateTotals);
    }

    private <T> PaginationView buildExtendedPagination(Long questionBankId, Long authorId, String pageParam,
                                                        PaginationParams parentPagination, Long courseId,
                                                        Integer authorsPage, Integer firstOtherPage,
                                                        Integer secondOtherPage, Integer thirdOtherPage,
                                                        PaginationResult<T> result) {
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put(ControllerSettings.ATTR_PAGE_NUMBER, parentPagination.page());
        filters.put(ControllerSettings.ATTR_COURSE_ID, courseId);
        filters.put("authorsPage", authorsPage);
        if ("mcPage".equals(pageParam)) {
            filters.put("tfPage", firstOtherPage);
            filters.put("errorsPage", secondOtherPage);
            filters.put("duplicatesPage", thirdOtherPage);
        } else if ("tfPage".equals(pageParam)) {
            filters.put("mcPage", firstOtherPage);
            filters.put("errorsPage", secondOtherPage);
            filters.put("duplicatesPage", thirdOtherPage);
        } else if ("errorsPage".equals(pageParam)) {
            filters.put("mcPage", firstOtherPage);
            filters.put("tfPage", secondOtherPage);
            filters.put("duplicatesPage", thirdOtherPage);
        } else {
            filters.put("mcPage", firstOtherPage);
            filters.put("tfPage", secondOtherPage);
            filters.put("errorsPage", thirdOtherPage);
        }
        return PaginationView.of("/question-banks/" + questionBankId + "/extended", pageParam,
                ControllerSettings.ATTR_PAGE_SIZE, result.page(), result.pageSize(), result.totalPages(),
                result.totalElements(), filters);
    }

    private String buildQuestionBankListBackUrl(Integer page, Integer pageSize, Long courseId) {
        StringBuilder url = new StringBuilder("/question-banks");
        String separator = "?";

        if (courseId != null && courseId > 0) {
            url.append(separator).append(ControllerSettings.ATTR_COURSE_ID).append("=").append(courseId);
            separator = "&";
        }
        if (page != null && page > 0) {
            url.append(separator).append(ControllerSettings.ATTR_PAGE_NUMBER).append("=").append(page);
            separator = "&";
        }
        if (pageSize != null && pageSize > 0) {
            url.append(separator).append(ControllerSettings.ATTR_PAGE_SIZE).append("=").append(pageSize);
        }

        return url.toString();
    }

    @PostMapping("")
    public String createQuestionBank(@ModelAttribute QuestionBankDto questionBankDto, RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        HttpEntity<QuestionBankUpsertDto> entity = sessionService.createAuthorizedRequest(toUpsertDto(questionBankDto));
        try {
            businessApiClient.postForEntity(apiBaseUrl + ControllerSettings.API_QUESTION_BANKS, entity, QuestionBankDto.class);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_QUESTION_BANK_CREATED_SUCCESS);
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_QUESTION_BANK_CREATE_FAILED);
            log.atError().setCause(e).addArgument(error.code()).log("Failed to create questionBank; code={}");
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG, error.message());
        }
        return ControllerSettings.VIEW_REDIRECT_QUESTION_BANK;
    }

    @GetMapping("/edit/{id}")
    public String editQuestionBankForm(@PathVariable(ControllerSettings.PATH_ID) Long id, @RequestParam(required = false) Long courseId,
                                       @RequestParam(required = false) Integer page,
                                       @RequestParam(required = false) Integer pageSize, Model model, RedirectAttributes redirectAttributes) {
        populateBankEditorContext(courseId, page, pageSize, model);
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());

        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        try {
            // Fetch all courses for dropdown
            List<CourseDto> allCourses = fetchCoursesFromAPI();
            model.addAttribute(ControllerSettings.ATTR_COURSES, allCourses);
            ResponseEntity<QuestionBankDto> response = businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTION_BANKS_SLASH + id, HttpMethod.GET, entity, QuestionBankDto.class);
            QuestionBankDto questionBankDto = response.getBody();
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK, questionBankDto);
            return ControllerSettings.QUESTION_BANK_EDITOR;
        } catch (HttpClientErrorException.NotFound e) {
            log.atWarn().addArgument(id).log("QuestionBank with id {} not found (404) during edit");
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG,
                    errorTranslator.translate(e, ControllerSettings.MSG_QUESTION_BANK_NOT_FOUND_DELETED).message());
            return ControllerSettings.VIEW_REDIRECT_QUESTION_BANK;
        } catch (HttpClientErrorException.Forbidden e) {
            log.atError().addArgument(id).log("Access forbidden to questionBank with id {} (403) during edit");
            sessionService.invalidateCurrentSession();
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG,
                    errorTranslator.translate(e, ControllerSettings.MSG_SESSION_EXPIRED_LOGIN_AGAIN).message());
            return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_QUESTION_BANK_LOAD_FOR_EDIT_FAILED);
            log.atError().setCause(e).addArgument(id).addArgument(error.code()).log("Failed to fetch questionBank for edit with id {}; code={}");
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG, error.message());
            return ControllerSettings.VIEW_REDIRECT_QUESTION_BANK;
        }
    }

    @PostMapping("/edit/{id}")
    public String updateQuestionBank(@PathVariable(ControllerSettings.PATH_ID) Long id, @ModelAttribute QuestionBankDto questionBankDto, RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        HttpEntity<QuestionBankUpsertDto> entity = sessionService.createAuthorizedRequest(toUpsertDto(questionBankDto));
        try {
            businessApiClient.put(apiBaseUrl + ControllerSettings.API_QUESTION_BANKS_SLASH + id, entity);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_QUESTION_BANK_UPDATED_SUCCESS);
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_QUESTION_BANK_UPDATE_FAILED);
            log.atError().setCause(e).addArgument(id).addArgument(error.code()).log("Failed to update questionBank with id {}; code={}");
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG, error.message());
        }
        return ControllerSettings.VIEW_REDIRECT_QUESTION_BANK;
    }

    @PostMapping("/delete/{id}")
    public String deleteQuestionBank(@PathVariable(ControllerSettings.PATH_ID) Long id, RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;
        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        try {
            businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTION_BANKS_SLASH + id, HttpMethod.DELETE, entity, Void.class);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_QUESTION_BANK_DELETED_SUCCESS);
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_QUESTION_BANK_DELETE_FAILED);
            log.atError().setCause(e).addArgument(id).addArgument(error.code()).log("Failed to delete questionBank with id {}; code={}");
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG, error.message());
        }
        return ControllerSettings.VIEW_REDIRECT_QUESTION_BANK;
    }

    @PostMapping("/save")
    public String saveQuestionBank(@ModelAttribute QuestionBankDto questionBankDto,
                                   @RequestParam(required = false) Long contextCourseId,
                                   @RequestParam(required = false) Integer page,
                                   @RequestParam(required = false) Integer pageSize, RedirectAttributes redirectAttributes, Model model) {
        populateBankEditorContext(contextCourseId, page, pageSize, model);
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        HttpEntity<QuestionBankUpsertDto> entity = sessionService.createAuthorizedRequest(toUpsertDto(questionBankDto));
        try {
            if (questionBankDto.getId() == null) {
                businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTION_BANKS, HttpMethod.POST, entity, QuestionBankDto.class);
                redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_QUESTION_BANK_CREATED_SUCCESS);
            } else {
                businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTION_BANKS_SLASH + questionBankDto.getId(), HttpMethod.PUT, entity, Void.class);
                redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_QUESTION_BANK_UPDATED_SUCCESS);
            }
        } catch (Exception ex) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(ex, ControllerSettings.MSG_QUESTION_BANK_SAVE_FAILED);
            log.atError().setCause(ex).addArgument(error.code()).log("Failed to save questionBank; code={}");
            if (error.code() == com.unitbv.myquiz.error.contract.ApiErrorCode.AUTHENTICATION_REQUIRED) {
                sessionService.invalidateCurrentSession();
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG, error.message());
            model.addAttribute(ControllerSettings.ATTR_ERROR_MSG, error.message());
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK, questionBankDto);
            try {
                model.addAttribute(ControllerSettings.ATTR_COURSES, fetchCoursesFromAPI());
            } catch (Exception ignored) {
                model.addAttribute(ControllerSettings.ATTR_COURSES, questionBankDto.getCourse() == null
                        ? List.of() : List.of(new CourseDto(null, questionBankDto.getCourse())));
            }
            return ControllerSettings.QUESTION_BANK_EDITOR;
        }
        return "redirect:" + buildQuestionBankListBackUrl(page, pageSize, contextCourseId);
    }

    private void populateBankEditorContext(Long courseId, Integer page, Integer pageSize, Model model) {
        model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, courseId);
        model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, page);
        model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, pageSize);
        model.addAttribute(ControllerSettings.ATTR_BACK_TO_QUESTION_BANKS_URL, buildQuestionBankListBackUrl(page, pageSize, courseId));
    }

    private QuestionBankUpsertDto toUpsertDto(QuestionBankDto questionBankDto) {
        return new QuestionBankUpsertDto(
                questionBankDto.getName(),
                questionBankDto.getCourse(),
                questionBankDto.getStudyYear());
    }

    @GetMapping("/new")
    public String newQuestionBank(@RequestParam(required = false) Long courseId,
                                  @RequestParam(required = false) Integer page,
                                  @RequestParam(required = false) Integer pageSize, Model model) {
        populateBankEditorContext(courseId, page, pageSize, model);
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());
        model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK, new QuestionBankDto());
        try {
            // Fetch all courses for dropdown
            model.addAttribute(ControllerSettings.ATTR_COURSES, fetchCoursesFromAPI());
            return ControllerSettings.QUESTION_BANK_EDITOR;
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(
                    e, ControllerSettings.MSG_QUESTION_BANK_LOAD_FAILED);
            log.atError().setCause(e).addArgument(error.code())
                    .log("Failed to load courses for new question bank; code={}");
            model.addAttribute(ControllerSettings.ATTR_ERROR_MSG, error.message());
            return ControllerSettings.QUESTION_BANK_EDITOR;
        }
    }

    @GetMapping("/{id}/export-mc")
    public void exportQuestionBankMC(@PathVariable(ControllerSettings.PATH_ID) Long id, HttpServletResponse response) throws IOException {
        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        String url = apiBaseUrl + ControllerSettings.API_QUESTION_BANKS_SLASH + id + "/export-mc";
        try {
            ResponseEntity<byte[]> apiResponse = businessApiClient.exchange(url, HttpMethod.GET, entity, byte[].class);
            response.setContentType("text/csv; charset=UTF-8");
            String filename = "questionBank_" + id + "_mc.csv";
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ControllerSettings.HEADER_ATTACHMENT_FILENAME_PREFIX + filename);
            byte[] body = apiResponse.getBody();
            if (body != null) {
                StreamUtils.copy(body, response.getOutputStream());
            }
        } catch (Exception e) {
            sendExportError(response, e, ControllerSettings.MSG_EXPORT_FAILED);
        }
    }

    @GetMapping("/{id}/export-tf")
    public void exportQuestionBankTrueFalse(@PathVariable(ControllerSettings.PATH_ID) Long id, HttpServletResponse response) throws IOException {
        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        String url = apiBaseUrl + ControllerSettings.API_QUESTION_BANKS_SLASH + id + "/export-tf";
        try {
            ResponseEntity<byte[]> apiResponse = businessApiClient.exchange(url, HttpMethod.GET, entity, byte[].class);
            response.setContentType("text/csv; charset=UTF-8");
            String filename = "questionBank_" + id + "_tf.csv";
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ControllerSettings.HEADER_ATTACHMENT_FILENAME_PREFIX + filename);
            byte[] body = apiResponse.getBody();
            if (body != null) {
                StreamUtils.copy(body, response.getOutputStream());
            }
        } catch (Exception e) {
            sendExportError(response, e, ControllerSettings.MSG_EXPORT_FAILED);
        }
    }

    @GetMapping("/{id}/export-xml")
    public void exportQuestionBankXml(@PathVariable(ControllerSettings.PATH_ID) Long id, HttpServletResponse response) throws IOException {
        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        String url = apiBaseUrl + ControllerSettings.API_QUESTION_BANKS_SLASH + id + "/export-xml";
        try {
            ResponseEntity<byte[]> apiResponse = businessApiClient.exchange(url, HttpMethod.GET, entity, byte[].class);
            response.setContentType("application/xml; charset=UTF-8");
            String filename = "questionBank_" + id + ".xml";
            String apiDisposition = apiResponse.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION);
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION, apiDisposition != null ? apiDisposition : ControllerSettings.HEADER_ATTACHMENT_FILENAME_PREFIX + filename);
            byte[] body = apiResponse.getBody();
            if (body != null) {
                StreamUtils.copy(body, response.getOutputStream());
            }
        } catch (Exception e) {
            sendExportError(response, e, ControllerSettings.MSG_EXPORT_FAILED);
        }
    }


    @PostMapping("/{id}/delete")
    public String getDeleteQuestionBank(@PathVariable(ControllerSettings.PATH_ID) Long id, @RequestParam(required = false) Integer page,
                                        @RequestParam(required = false) Integer pageSize,
                                        @RequestParam(required = false) Long courseId, RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;
        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        try {
            businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTION_BANKS_SLASH + id, HttpMethod.DELETE, entity, Void.class);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_QUESTION_BANK_DELETED_SUCCESS);
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_QUESTION_BANK_DELETE_FAILED);
            log.atError().setCause(e).addArgument(id).addArgument(error.code()).log("Failed to delete questionBank with id {} via POST; code={}");
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG, error.message());
        }
        return "redirect:" + buildQuestionBankListBackUrl(page, pageSize, courseId);
    }

    @GetMapping("/{id}/statistics")
    public String questionBankStatistics(@PathVariable(ControllerSettings.PATH_ID) Long id,
                                         @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                                         @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
                                         @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) Long courseId,
                                         Model model) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        model.addAttribute(ControllerSettings.ATTR_BACK_TO_QUESTION_BANK_URL,
                buildQuestionBankListBackUrl(pagination.page(), pagination.pageSize(), courseId));
        model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());
        model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, courseId);
        model.addAttribute(ControllerSettings.ATTR_PAGE_NUMBER, pagination.page());
        model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, pagination.pageSize());

        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        String url = apiBaseUrl + ControllerSettings.API_QUESTION_BANKS + "/" + id + "/statistics";
        try {
            ResponseEntity<QuestionBankStatisticsDto> response = businessApiClient.exchange(url, HttpMethod.GET, entity, QuestionBankStatisticsDto.class);
            QuestionBankStatisticsDto stats = response.getBody();
            if (stats != null) {
                model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK, stats.getQuestionBank());
                model.addAttribute(ControllerSettings.ATTR_AUTHOR_STATS, stats.getAuthorStats());
            } else {
                model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK, new QuestionBankDto());
                model.addAttribute(ControllerSettings.ATTR_AUTHOR_STATS, new ArrayList<>());
            }
            return ControllerSettings.VIEW_QUESTION_BANK_STATISTICS;
        } catch (HttpClientErrorException.NotFound e) {
            log.atWarn().addArgument(id).log("QuestionBank with id {} not found for statistics (404)");
            model.addAttribute(ControllerSettings.ATTR_ERROR_MSG,
                    errorTranslator.translate(e, ControllerSettings.MSG_QUESTION_BANK_NOT_FOUND).message());
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK, new QuestionBankDto());
            model.addAttribute(ControllerSettings.ATTR_AUTHOR_STATS, new ArrayList<>());
            return ControllerSettings.VIEW_QUESTION_BANK_STATISTICS;
        } catch (HttpClientErrorException.Forbidden e) {
            log.atError().addArgument(id).log("Access forbidden to statistics for questionBank {} (403)");
            model.addAttribute(ControllerSettings.ATTR_ERROR_MSG,
                    errorTranslator.translate(e, ControllerSettings.MSG_ACCESS_DENIED_PLAIN).message());
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK, new QuestionBankDto());
            model.addAttribute(ControllerSettings.ATTR_AUTHOR_STATS, new ArrayList<>());
            return ControllerSettings.VIEW_QUESTION_BANK_STATISTICS;
        } catch (Exception e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_COULD_NOT_LOAD_STATISTICS);
            log.atError().setCause(e).addArgument(id).addArgument(error.code()).log("Failed to fetch statistics for questionBank {}; code={}");
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK, new QuestionBankDto());
            model.addAttribute(ControllerSettings.ATTR_AUTHOR_STATS, new ArrayList<>());
            model.addAttribute(ControllerSettings.ATTR_ERROR_MSG, error.message());
            return ControllerSettings.VIEW_QUESTION_BANK_STATISTICS;
        }
    }

    private void sendExportError(HttpServletResponse response, Throwable failure, String fallbackMessage) throws IOException {
        ApiErrorTranslator.UiError error = errorTranslator.translate(failure, fallbackMessage);
        log.atError().setCause(failure).addArgument(error.code()).log("QuestionBank export failed; code={}");
        response.sendError(error.code().defaultStatus(), error.message());
    }
}
