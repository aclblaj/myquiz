package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.dto.CourseDto;
import com.unitbv.myquiz.api.dto.CourseDuplicateRecomputeResultDto;
import com.unitbv.myquiz.api.dto.CourseUpsertDto;
import com.unitbv.myquiz.api.dto.DuplicateDeletionJobDto;
import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.api.util.PaginationParams;
import com.unitbv.myquiz.api.util.PaginationSupport;
import com.unitbv.myquiz.api.util.PaginationResult;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.service.BusinessApiClient;
import com.unitbv.myquiz.thy.service.SessionService;
import com.unitbv.myquiz.thy.pagination.PaginationView;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Thymeleaf controller for Course management operations.
 * Handles course listing, filtering, creation, editing, and deletion.
 * Provides server-side rendering for course-related pages.
 */
@Controller
@RequestMapping("/courses")
public class ThyCourseController {
    private static final Logger log = LoggerFactory.getLogger(ThyCourseController.class);

    private record CoursePageResult(List<CourseDto> courses, int currentPage, int totalPages, int totalElements) {
    }

    private final BusinessApiClient businessApiClient;
    private final SessionService sessionService;
    private final ApiErrorTranslator errorTranslator;
    @Value("${MYQUIZ_API_BASE_URL}")
    private String apiBaseUrl;

    @Autowired
    public ThyCourseController(BusinessApiClient businessApiClient, SessionService sessionService,
                               ApiErrorTranslator errorTranslator) {
        this.businessApiClient = businessApiClient;
        this.sessionService = sessionService;
        this.errorTranslator = errorTranslator;
    }

    @GetMapping({"/", ""})
    public String listAll(Model model, @RequestParam(value = ControllerSettings.ATTR_SELECTED_COURSE_ID, required = false) Long selectedCourseId,
                          @RequestParam(value = ControllerSettings.ATTR_SELECTED_YEAR, required = false) String selectedYear,
                          @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                          @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize) {
        return renderCourseList(selectedCourseId, selectedYear, page, pageSize, model);
    }

    @RequestMapping(value = "/filter", method = {RequestMethod.GET, RequestMethod.POST})
    public String filterCourses(@RequestParam(value = ControllerSettings.ATTR_SELECTED_COURSE_ID, required = false) Long selectedCourseId,
                                @RequestParam(value = ControllerSettings.ATTR_SELECTED_YEAR, required = false) String selectedYear,
                                @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                                @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize, Model model) {
        return renderCourseList(selectedCourseId, selectedYear, page, pageSize, model);
    }

    private String renderCourseList(Long selectedCourseId, String selectedYear, Integer page, Integer pageSize, Model model) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }

        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        Object loggedInUser = sessionService.getLoggedInUser();

        try {
            HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
            CourseDto[] allCourses = fetchAllCourses(entity);
            List<CourseDto> filteredCourses = filterCoursesInMemory(allCourses, selectedCourseId, selectedYear);
            CoursePageResult pageResult = paginateCourses(filteredCourses, pagination);
            Set<String> uniqueYears = extractUniqueYears(allCourses);

            populateCourseListModelFromData(model, allCourses, selectedCourseId, selectedYear, pagination.pageSize(), pageResult, uniqueYears);
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, loggedInUser);
            return ControllerSettings.VIEW_COURSE_LIST;
        } catch (RestClientException ex) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(ex, ControllerSettings.MSG_UNEXPECTED_ERROR_RETRY_LATER);
            log.error("Course list request failed with code={} traceId={}", error.code(), error.traceId(), ex);
            if (handleAuthenticationFailure(error)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            populateCourseListModelFallback(model, selectedCourseId, selectedYear, pagination);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, loggedInUser);
            return ControllerSettings.VIEW_COURSE_LIST;
        } catch (RuntimeException ex) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(ex, ControllerSettings.MSG_UNEXPECTED_ERROR_RETRY_LATER);
            log.error("Unexpected course list failure with code={}", error.code(), ex);
            populateCourseListModelFallback(model, selectedCourseId, selectedYear, pagination);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, loggedInUser);
            return ControllerSettings.VIEW_COURSE_LIST;
        }
    }

    /**
     * Fetches all courses from API and returns an empty array when API body is null.
     */
    private CourseDto[] fetchAllCourses(HttpEntity<Void> entity) {
        CourseDto[] allCourses = businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_COURSES, HttpMethod.GET, entity, CourseDto[].class).getBody();
        return allCourses != null ? allCourses : new CourseDto[0];
    }

    /**
     * Applies selected course and year filters in memory.
     */
    private List<CourseDto> filterCoursesInMemory(CourseDto[] allCourses, Long selectedCourseId, String selectedYear) {
        List<CourseDto> filteredCourses = Arrays.asList(allCourses);

        if (selectedCourseId != null && selectedCourseId > 0) {
            filteredCourses = filteredCourses.stream().filter(course -> course.getId() != null && course.getId().equals(selectedCourseId)).toList();
        }
        if (selectedYear != null && !selectedYear.isBlank()) {
            filteredCourses = filteredCourses.stream().filter(course -> selectedYear.equals(course.getUniversityYear())).toList();
        }

        return filteredCourses;
    }

    /**
     * Computes paginated course slice and metadata for the current filters.
     */
    private CoursePageResult paginateCourses(List<CourseDto> filteredCourses, PaginationParams pagination) {
        PaginationResult<CourseDto> pageResult = PaginationSupport.paginate(filteredCourses, pagination);
        return new CoursePageResult(pageResult.items(), pageResult.page(), pageResult.totalPages(), Math.toIntExact(pageResult.totalElements()));
    }

    /**
     * Extracts distinct non-null university years for the filter dropdown.
     */
    private Set<String> extractUniqueYears(CourseDto[] allCourses) {
        return Arrays.stream(allCourses).map(CourseDto::getUniversityYear).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    /**
     * Populates model with course list data from filtered/paginated result.
     */
    private void populateCourseListModelFromData(Model model, CourseDto[] allCourses, Long selectedCourseId, String selectedYear, int pageSize,
                                                 CoursePageResult pageResult, Set<String> uniqueYears) {
        model.addAttribute(ControllerSettings.ATTR_COURSES, Arrays.asList(allCourses));
        model.addAttribute(ControllerSettings.ATTR_FILTER_COURSES, pageResult.courses());
        model.addAttribute(ControllerSettings.ATTR_YEARS, uniqueYears);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, selectedCourseId);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_YEAR, selectedYear);
        model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, pageResult.currentPage());
        model.addAttribute(ControllerSettings.ATTR_TOTAL_PAGES, pageResult.totalPages());
        model.addAttribute(ControllerSettings.ATTR_TOTAL_ELEMENTS, pageResult.totalElements());
        model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, pageSize);
        addPaginationModel(model, pageResult.currentPage(), pageSize, pageResult.totalPages(), pageResult.totalElements(), selectedCourseId, selectedYear);
    }

    /**
     * Populates model with fallback/error state for course list.
     */
    private void populateCourseListModelFallback(Model model, Long selectedCourseId, String selectedYear, PaginationParams pagination) {
        model.addAttribute(ControllerSettings.ATTR_COURSES, new CourseDto[0]);
        model.addAttribute(ControllerSettings.ATTR_FILTER_COURSES, List.of());
        model.addAttribute(ControllerSettings.ATTR_YEARS, Set.of());
        model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, selectedCourseId);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_YEAR, selectedYear);
        model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, pagination.page());
        model.addAttribute(ControllerSettings.ATTR_TOTAL_PAGES, 1);
        model.addAttribute(ControllerSettings.ATTR_TOTAL_ELEMENTS, 0);
        model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, pagination.pageSize());
        addPaginationModel(model, pagination.page(), pagination.pageSize(), 0, 0, selectedCourseId, selectedYear);
        model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_UNEXPECTED_ERROR_RETRY_LATER);
    }

    private void addPaginationModel(Model model, int page, int pageSize, int totalPages, long totalElements,
                                    Long selectedCourseId, String selectedYear) {
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("selectedCourseId", selectedCourseId);
        filters.put("selectedYear", selectedYear);
        model.addAttribute(ControllerSettings.ATTR_PAGINATION,
                PaginationView.of("/courses", page, pageSize, totalPages, totalElements, filters));
    }

    @GetMapping("/{id}")
    public String getCourseById(@PathVariable(ControllerSettings.PATH_ID) Long id, Model model) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }

        try {
            HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
            CourseDto course = businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_COURSES + id, HttpMethod.GET, entity, CourseDto.class).getBody();
            model.addAttribute(ControllerSettings.ATTR_COURSE, course);
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());
            return ControllerSettings.VIEW_COURSE_DETAILS;
        } catch (RestClientException ex) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(ex, ControllerSettings.MSG_COURSE_NOT_FOUND_EXPORT);
            if (handleAuthenticationFailure(error)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            return ControllerSettings.VIEW_COURSE_LIST;
        } catch (RuntimeException ex) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(ex, ControllerSettings.DEFAULT_INTERNAL_ERROR);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            return ControllerSettings.VIEW_COURSE_LIST;
        }
    }

    @PostMapping({"", "/"})
    public String createCourse(@ModelAttribute CourseUpsertDto courseDto, @RequestParam(required = false) Long selectedCourseId,
                               @RequestParam(required = false) String selectedYear, @RequestParam(required = false) Integer page,
                               @RequestParam(required = false) Integer pageSize, RedirectAttributes redirectAttributes, Model model) {
        model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, selectedCourseId);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_YEAR, selectedYear);
        model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, page);
        model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, pageSize);
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }

        try {
            HttpEntity<CourseUpsertDto> entity = sessionService.createAuthorizedRequest(courseDto);
            businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_COURSES, HttpMethod.POST, entity, CourseDto.class);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_COURSE_CREATED_SUCCESS);
            return buildCourseListRedirectUrl(selectedCourseId, selectedYear, page, pageSize);
        } catch (RestClientException ex) {
            if (handleRedirectFailure(ex, redirectAttributes, ControllerSettings.MSG_ERROR_PROCESSING_ACTION_RETRY)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            return renderCourseEditorFailure(courseDto, null, redirectAttributes, model);
        } catch (RuntimeException ex) {
            if (handleRedirectFailure(ex, redirectAttributes, ControllerSettings.MSG_ERROR_PROCESSING_ACTION_RETRY)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            return renderCourseEditorFailure(courseDto, null, redirectAttributes, model);
        }
    }

    private String renderCourseEditorFailure(CourseUpsertDto course, Long id, RedirectAttributes flash, Model model) {
        model.addAttribute(ControllerSettings.ATTR_COURSE, course);
        model.addAttribute(ControllerSettings.ATTR_COURSE_ID, id);
        model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, flash.getFlashAttributes().get(ControllerSettings.ATTR_ERROR_MSG));
        return ControllerSettings.VIEW_COURSE_EDIT;
    }

    @PutMapping("/{id}")
    public String updateCourse(@PathVariable(ControllerSettings.PATH_ID) Long id, @ModelAttribute CourseUpsertDto courseDto, RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }

        try {
            HttpEntity<CourseUpsertDto> entity = sessionService.createAuthorizedRequest(courseDto);
            businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_COURSES + id, HttpMethod.PUT, entity, Void.class);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_COURSE_UPDATED_SUCCESS);
            return ControllerSettings.VIEW_REDIRECT_COURSES;
        } catch (RestClientException ex) {
            if (handleRedirectFailure(ex, redirectAttributes, ControllerSettings.MSG_ERROR_PROCESSING_ACTION_RETRY)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            return ControllerSettings.VIEW_REDIRECT_COURSES;
        } catch (RuntimeException ex) {
            if (handleRedirectFailure(ex, redirectAttributes, ControllerSettings.MSG_ERROR_PROCESSING_ACTION_RETRY)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            return ControllerSettings.VIEW_REDIRECT_COURSES;
        }
    }

    @DeleteMapping("/{id}")
    public String deleteCourse(@PathVariable(ControllerSettings.PATH_ID) Long id, RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }

        try {
            HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
            businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_COURSES + id, HttpMethod.DELETE, entity, Void.class);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_COURSE_DELETED_SUCCESS);
            return ControllerSettings.VIEW_REDIRECT_COURSES;
        } catch (RestClientException ex) {
            if (handleRedirectFailure(ex, redirectAttributes, ControllerSettings.MSG_ERROR_PROCESSING_ACTION_RETRY)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            return ControllerSettings.VIEW_REDIRECT_COURSES;
        } catch (RuntimeException ex) {
            if (handleRedirectFailure(ex, redirectAttributes, ControllerSettings.MSG_ERROR_PROCESSING_ACTION_RETRY)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            return ControllerSettings.VIEW_REDIRECT_COURSES;
        }
    }

    @GetMapping("/new")
    public String newCourse(@RequestParam(required = false) Long selectedCourseId,
                            @RequestParam(required = false) String selectedYear,
                            @RequestParam(required = false) Integer page,
                            @RequestParam(required = false) Integer pageSize, Model model) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }

        model.addAttribute(ControllerSettings.ATTR_COURSE, new CourseUpsertDto());
        model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, selectedCourseId);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_YEAR, selectedYear);
        model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, page);
        model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, pageSize);
        model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());
        return ControllerSettings.VIEW_COURSE_EDIT;
    }

    @GetMapping("/edit/{id}")
    public String editCourse(@PathVariable(ControllerSettings.PATH_ID) Long id,
                             @RequestParam(required = false) Long selectedCourseId,
                             @RequestParam(required = false) String selectedYear,
                             @RequestParam(required = false) Integer page,
                             @RequestParam(required = false) Integer pageSize, Model model) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }

        try {
            HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
            CourseDto course = businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_COURSES + id, HttpMethod.GET, entity, CourseDto.class).getBody();
            model.addAttribute(ControllerSettings.ATTR_COURSE, CourseUpsertDto.from(course));
            model.addAttribute(ControllerSettings.ATTR_COURSE_ID, id);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, selectedCourseId);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_YEAR, selectedYear);
            model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, PaginationSupport.normalize(page, pageSize).page());
            model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, PaginationSupport.normalize(page, pageSize).pageSize());
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());
            return ControllerSettings.VIEW_COURSE_EDIT;
        } catch (RestClientException ex) {
            if (handleModelFailure(ex, model, ControllerSettings.MSG_COURSE_NOT_FOUND_EXPORT)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            return ControllerSettings.VIEW_COURSE_LIST;
        } catch (RuntimeException ex) {
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE,
                    errorTranslator.translate(ex, ControllerSettings.DEFAULT_INTERNAL_ERROR).message());
            return ControllerSettings.VIEW_COURSE_LIST;
        }
    }

    @PostMapping("/edit/{id}")
    public String saveEditedCourse(@PathVariable(ControllerSettings.PATH_ID) Long id, @ModelAttribute CourseUpsertDto courseDto,
                                   @RequestParam(required = false) Long selectedCourseId,
                                   @RequestParam(required = false) String selectedYear,
                                   @RequestParam(required = false) Integer page,
                                   @RequestParam(required = false) Integer pageSize, RedirectAttributes redirectAttributes, Model model) {
        String result = updateCourse(id, courseDto, redirectAttributes);
        if (ControllerSettings.VIEW_REDIRECT_COURSES.equals(result)
                && redirectAttributes.getFlashAttributes().containsKey(ControllerSettings.ATTR_ERROR_MSG)) {
            model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, selectedCourseId);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_YEAR, selectedYear);
            model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, page);
            model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, pageSize);
            return renderCourseEditorFailure(courseDto, id, redirectAttributes, model);
        }
        return ControllerSettings.VIEW_REDIRECT_COURSES.equals(result)
                ? buildCourseListRedirectUrl(selectedCourseId, selectedYear, page, pageSize) : result;
    }

    @PostMapping("/{id}/delete")
    public String deleteCourseView(@PathVariable(ControllerSettings.PATH_ID) Long id, @RequestParam(required = false) Long selectedCourseId,
                                   @RequestParam(required = false) String selectedYear,
                                   @RequestParam(required = false) Integer page,
                                   @RequestParam(required = false) Integer pageSize, RedirectAttributes redirectAttributes) {
        String result = deleteCourse(id, redirectAttributes);
        return ControllerSettings.VIEW_REDIRECT_COURSES.equals(result)
                ? buildCourseListRedirectUrl(selectedCourseId, selectedYear, page, pageSize) : result;
    }

    @PostMapping("/{id}/recompute-duplicates")
    public String recomputeCourseDuplicates(@PathVariable(ControllerSettings.PATH_ID) Long id, @RequestParam(value = ControllerSettings.ATTR_SELECTED_COURSE_ID, required = false) Long selectedCourseId,
                                            @RequestParam(value = ControllerSettings.ATTR_SELECTED_YEAR, required = false) String selectedYear,
                                            @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                                            @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize, RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }

        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        String endpoint = UriComponentsBuilder.fromUriString(apiBaseUrl + ControllerSettings.API_COURSES + id)
                .path(ControllerSettings.API_COURSES_RECOMPUTE_DUPLICATES_SUFFIX)
                .toUriString();
        try {
            ResponseEntity<CourseDuplicateRecomputeResultDto> response = businessApiClient.exchange(endpoint, HttpMethod.POST, entity, CourseDuplicateRecomputeResultDto.class);
            CourseDuplicateRecomputeResultDto result = response.getBody();
            if (result != null) {
                redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE, formatRecomputeResultMessage(result));
            } else {
                redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE, ControllerSettings.MSG_RECOMPUTE_COMPLETED);
            }
        } catch (RestClientException e) {
            if (handleRedirectFailure(e, redirectAttributes, ControllerSettings.MSG_COULD_NOT_RECOMPUTE_DUPLICATES)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
        }

        return buildCourseListRedirectUrl(selectedCourseId, selectedYear, page, pageSize);
    }

    /**
     * Formats recompute duplicates result into a readable flash message.
     */
    private String formatRecomputeResultMessage(CourseDuplicateRecomputeResultDto result) {
        return ControllerSettings.MSG_RECOMPUTE_STARTED_PREFIX
                + result.getStartedAt()
                + " | finished: "
                + result.getEndedAt()
                + " | duration: "
                + result.getDurationMs()
                + " ms"
                + " | MC: "
                + result.getMultichoiceQuestions()
                + " | TF: "
                + result.getTruefalseQuestions()
                + " | links removed: "
                + result.getDuplicateLinksRemoved()
                + " | duplicate errors removed: "
                + result.getDuplicateErrorsRemoved()
                + " | duplicate errors created: "
                + result.getDuplicateErrorsCreated();
    }

    /**
     * Builds redirect URL to course list while preserving filters and pagination context.
     */
    private String buildCourseListRedirectUrl(Long selectedCourseId, String selectedYear, Integer page, Integer pageSize) {
        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        StringBuilder redirectUrl = new StringBuilder(ControllerSettings.VIEW_REDIRECT_COURSES);
        String separator = "?";
        if (selectedCourseId != null && selectedCourseId > 0) {
            redirectUrl.append(separator).append(ControllerSettings.ATTR_SELECTED_COURSE_ID).append("=").append(selectedCourseId);
            separator = "&";
        }
        if (selectedYear != null && !selectedYear.isBlank()) {
            redirectUrl.append(separator).append(ControllerSettings.ATTR_SELECTED_YEAR).append("=").append(URLEncoder.encode(selectedYear, StandardCharsets.UTF_8));
            separator = "&";
        }
        if (pagination.page() > 0) {
            redirectUrl.append(separator).append(ControllerSettings.ATTR_PAGE_NUMBER).append("=").append(pagination.page());
            separator = "&";
        }
        if (pagination.pageSize() > 0) {
            redirectUrl.append(separator).append(ControllerSettings.ATTR_PAGE_SIZE).append("=").append(pagination.pageSize());
        }
        return redirectUrl.toString();
    }

    @PostMapping("/{id}/delete-duplicate-questions")
    public String deleteDuplicateQuestionsInCourse(@PathVariable(ControllerSettings.PATH_ID) Long id, @RequestParam(value = ControllerSettings.ATTR_SELECTED_COURSE_ID, required = false) Long selectedCourseId,
                                                   @RequestParam(value = ControllerSettings.ATTR_SELECTED_YEAR, required = false) String selectedYear,
                                                   @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                                                   @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize, RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }

        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        String endpoint = UriComponentsBuilder.fromUriString(apiBaseUrl + ControllerSettings.API_COURSES + id)
                .path("/delete-duplicate-questions")
                .toUriString();
        try {
            ResponseEntity<DuplicateDeletionJobDto> response = businessApiClient.exchange(endpoint, HttpMethod.POST, entity, DuplicateDeletionJobDto.class);
            DuplicateDeletionJobDto job = response.getBody();
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_MESSAGE,
                job != null ? "Duplicate questions deletion queued (job " + job.getJobId() + "). Status: " + job.getStatus()
                        : "Duplicate questions deletion queued. Check the job status shortly.");
        } catch (RestClientException e) {
            if (handleRedirectFailure(e, redirectAttributes, "Could not delete duplicate questions. Please try again later.")) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
        }

        return buildCourseListRedirectUrl(selectedCourseId, selectedYear, page, pageSize);
    }

    @GetMapping("/{id}/export-xml")
    public void exportCourseXml(@PathVariable(ControllerSettings.PATH_ID) Long id, HttpServletResponse response) throws IOException {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            response.sendRedirect(ControllerSettings.PATH_AUTH_LOGIN);
            return;
        }

        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        String url = UriComponentsBuilder.fromUriString(apiBaseUrl + ControllerSettings.API_COURSES + id)
                .path(ControllerSettings.API_COURSES_EXPORT_XML_SUFFIX)
                .toUriString();
        try {
            ResponseEntity<byte[]> apiResponse = businessApiClient.exchange(url, HttpMethod.GET, entity, byte[].class);
            response.setContentType("application/xml; charset=UTF-8");
            String filename = ControllerSettings.FILE_COURSE_XML_PREFIX + id + ControllerSettings.FILE_COURSE_XML_SUFFIX;
            String apiDisposition = apiResponse.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION);
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION, apiDisposition != null ? apiDisposition : ControllerSettings.HEADER_ATTACHMENT_FILENAME_PREFIX + filename);
            byte[] body = apiResponse.getBody();
            if (body != null) {
                StreamUtils.copy(body, response.getOutputStream());
            }
        } catch (IOException e) {
            log.atError().setCause(e).addArgument(id).log("I/O failure while exporting XML for course {}");
            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, ControllerSettings.MSG_EXPORT_FAILED);
        } catch (RestClientException e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_EXPORT_FAILED);
            log.atError().setCause(e).addArgument(id).addArgument(error.code()).addArgument(error.traceId()).log("Course XML export failed for id={} code={} traceId={}");
            response.sendError(error.code().defaultStatus(), error.message());
        } catch (RuntimeException e) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(e, ControllerSettings.MSG_EXPORT_FAILED);
            log.atError().setCause(e).addArgument(id).addArgument(error.code()).log("Unexpected course XML export failure for id={} code={}");
            response.sendError(error.code().defaultStatus(), error.message());
        }
    }

    @GetMapping("/default-courses")
    public String showDefaultCoursesForm(Model model) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }

        Object loggedInUser = sessionService.getLoggedInUser();
        model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, loggedInUser);
        return ControllerSettings.VIEW_DEFAULT_COURSES_FORM;
    }

    @PostMapping("/default-courses")
    public String createDefaultCourses(RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return redirect;
        }

        try {
            HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
            ResponseEntity<Integer> response = businessApiClient.exchange(
                    apiBaseUrl + ControllerSettings.API_COURSES + ControllerSettings.API_COURSES_CREATE_DEFAULTS_SUFFIX,
                    HttpMethod.POST,
                    entity,
                    Integer.class
            );
            Integer createdCount = response.getBody();
            redirectAttributes.addFlashAttribute(
                    ControllerSettings.ATTR_MESSAGE,
                    ControllerSettings.MSG_DEFAULT_COURSES_CREATED_PREFIX + (createdCount != null ? createdCount : 0) + ControllerSettings.MSG_DEFAULT_COURSES_CREATED_SUFFIX
            );
        } catch (RestClientException e) {
            if (handleRedirectFailure(e, redirectAttributes, ControllerSettings.MSG_COULD_NOT_CREATE_DEFAULT_COURSES)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
        } catch (RuntimeException e) {
            if (handleRedirectFailure(e, redirectAttributes, ControllerSettings.MSG_COULD_NOT_CREATE_DEFAULT_COURSES)) {
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
        }

        return ControllerSettings.VIEW_REDIRECT_COURSES;
    }

    private boolean handleAuthenticationFailure(ApiErrorTranslator.UiError error) {
        if (error.code() == ApiErrorCode.AUTHENTICATION_REQUIRED) {
            sessionService.invalidateCurrentSession();
            return true;
        }
        return false;
    }

    private boolean handleRedirectFailure(Throwable failure, RedirectAttributes redirectAttributes, String fallbackMessage) {
        ApiErrorTranslator.UiError error = errorTranslator.translate(failure, fallbackMessage);
        log.error("Course operation failed with code={} traceId={}", error.code(), error.traceId(), failure);
        if (handleAuthenticationFailure(error)) {
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG,
                    ControllerSettings.MSG_SESSION_EXPIRED_LOGIN_AGAIN);
            return true;
        }
        redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MSG, error.message());
        return false;
    }

    private boolean handleModelFailure(Throwable failure, Model model, String fallbackMessage) {
        ApiErrorTranslator.UiError error = errorTranslator.translate(failure, fallbackMessage);
        log.error("Course page request failed with code={} traceId={}", error.code(), error.traceId(), failure);
        model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
        return handleAuthenticationFailure(error);
    }
}
