package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.dto.AuthorDto;
import com.unitbv.myquiz.api.dto.AuthorSummaryDto;
import com.unitbv.myquiz.api.dto.DuplicateUnlinkRequestDto;
import com.unitbv.myquiz.api.dto.QuestionBankDto;
import com.unitbv.myquiz.api.dto.QuestionCorrectionDto;
import com.unitbv.myquiz.api.dto.QuestionDto;
import com.unitbv.myquiz.api.dto.QuestionErrorDto;
import com.unitbv.myquiz.api.dto.QuestionFilterRequestDto;
import com.unitbv.myquiz.api.dto.QuestionFilterResponseDto;
import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.api.types.QuestionType;
import com.unitbv.myquiz.api.util.PaginationParams;
import com.unitbv.myquiz.api.util.PaginationResult;
import com.unitbv.myquiz.api.util.PaginationSupport;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.thy.service.BusinessApiClient;
import com.unitbv.myquiz.thy.service.QuestionCorrectionService;
import com.unitbv.myquiz.thy.service.SessionService;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.pagination.PaginationView;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Thymeleaf controller for Question management operations.
 * Handles question listing, filtering, creation, editing, and deletion.
 * Supports both multiple choice and true/false question types.
 * Provides server-side rendering for question-related pages.
 */
@Controller
@RequestMapping({ControllerSettings.API_QUESTIONS})
public class ThyQuestionController {
    private static final Logger log = LoggerFactory.getLogger(ThyQuestionController.class);

    private record QuestionNavigationContext(Integer page, Integer pageSize, Long courseId, Long authorId,
                                             String type, Long questionBankId, String backUrl) {
    }

    private final BusinessApiClient businessApiClient;
    private final SessionService sessionService;
    private final QuestionCorrectionService correctionService;
    private final ApiErrorTranslator errorTranslator;

    @Value("${MYQUIZ_API_BASE_URL}")
    private String apiBaseUrl;

    @Autowired
    public ThyQuestionController(SessionService sessionService, BusinessApiClient businessApiClient,
                                 QuestionCorrectionService correctionService,
                                 ApiErrorTranslator errorTranslator) {
        this.sessionService = sessionService;
        this.businessApiClient = businessApiClient;
        this.correctionService = correctionService;
        this.errorTranslator = errorTranslator;
    }

    private static String getQuestionView(String type) {
        log.info("Determining view for question type: {}", type);
        String viewName;
        if (type != null) {
            if (type.equalsIgnoreCase(QuestionType.MULTICHOICE.name())) {
                viewName = ControllerSettings.QUESTION_EDITOR_MULTICHOICE;
            } else if (type.equalsIgnoreCase(QuestionType.TRUEFALSE.name())) {
                viewName = ControllerSettings.QUESTION_EDITOR_TRUEFALSE;
            } else {
                viewName = ControllerSettings.VIEW_QUESTION_LIST;
            }
        } else {
            viewName = ControllerSettings.VIEW_QUESTION_LIST;
        }
        return viewName;
    }

    @GetMapping({"/", ""})
    public String listAllQuestions(@RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false, defaultValue = ControllerSettings.DEFAULT_PAGE) Integer page,
                                   @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) String courseIdParam,
                                   @RequestParam(value = ControllerSettings.ATTR_AUTHOR_ID, required = false) String authorIdParam,
                                   @RequestParam(value = ControllerSettings.PARAM_TYPE, required = false) String type,
                                   @RequestParam(value = ControllerSettings.ATTR_QUESTION_BANK_ID, required = false) String questionBankIdParam,
                                   @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
                                   @RequestParam(value = ControllerSettings.PARAM_MC_PAGE, required = false) Integer mcPage,
                                   @RequestParam(value = ControllerSettings.PARAM_TF_PAGE, required = false) Integer tfPage,
                                   @RequestParam(value = ControllerSettings.PARAM_ERRORS_PAGE, required = false) Integer errorsPage,
                                   Model model) {
        log.info("Listing all questions");
        Long courseId = parseOptionalLong(courseIdParam, ControllerSettings.ATTR_COURSE_ID);
        Long authorId = parseOptionalLong(authorIdParam, ControllerSettings.ATTR_AUTHOR_ID);
        Long questionBankId = parseOptionalLong(questionBankIdParam, ControllerSettings.ATTR_QUESTION_BANK_ID);
        return renderQuestionList(page, courseId, authorId, type, questionBankId, pageSize,
                mcPage, tfPage, errorsPage, model);
    }

    @RequestMapping(value = "/filter", method = {RequestMethod.GET, RequestMethod.POST})
    public String filterQuestions(@RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false, defaultValue = ControllerSettings.DEFAULT_PAGE) Integer page,
                                  @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) String courseIdParam,
                                  @RequestParam(value = ControllerSettings.ATTR_AUTHOR_ID, required = false) String authorIdParam,
                                  @RequestParam(value = ControllerSettings.PARAM_TYPE, required = false) String type,
                                  @RequestParam(value = ControllerSettings.ATTR_QUESTION_BANK_ID, required = false) String questionBankIdParam,
                                  @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
                                  @RequestParam(value = ControllerSettings.PARAM_MC_PAGE, required = false) Integer mcPage,
                                  @RequestParam(value = ControllerSettings.PARAM_TF_PAGE, required = false) Integer tfPage,
                                  @RequestParam(value = ControllerSettings.PARAM_ERRORS_PAGE, required = false) Integer errorsPage,
                                  Model model) {
        log.info("Filtering questions");
        Long courseId = parseOptionalLong(courseIdParam, ControllerSettings.ATTR_COURSE_ID);
        Long authorId = parseOptionalLong(authorIdParam, ControllerSettings.ATTR_AUTHOR_ID);
        Long questionBankId = parseOptionalLong(questionBankIdParam, ControllerSettings.ATTR_QUESTION_BANK_ID);
        return renderQuestionList(page, courseId, authorId, type, questionBankId, pageSize,
                mcPage, tfPage, errorsPage, model);
    }


    private String renderQuestionList(
            Integer page, Long courseId, Long authorId, String type,
            Long questionBankId, Integer pageSize, Integer mcPage, Integer tfPage,
            Integer errorsPage, Model model) {
        log.info("Listing all questions with filters - page: {}, courseId: {}, authorId: {}, type: {}, questionBankId: {}, pageSize: {}", page, courseId, authorId, type, questionBankId, pageSize);

        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            model.addAttribute(ControllerSettings.ATTR_QUESTIONS, new QuestionDto[0]);
            model.addAttribute(ControllerSettings.ATTR_AUTHORS, new AuthorDto[0]);
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANKS, new QuestionBankDto[0]);
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, null);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_LOGIN_REQUIRED_TO_VIEW_QUESTIONS);
            return ControllerSettings.VIEW_QUESTION_LIST;
        }

        if (type != null && type.trim().isEmpty()) {
            type = null;
        }

        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        int safePage = pagination.page();
        int safePageSize = pagination.pageSize();

        Object loggedInUser = sessionService.getLoggedInUser();
        try {
            String filterUrl = apiBaseUrl + ControllerSettings.API_QUESTIONS_FILTER;
            QuestionType questionType = getQuestionTypeFromString(type);
            QuestionFilterRequestDto filterInputDto = new QuestionFilterRequestDto();
            filterInputDto.setCourseId(courseId);
            filterInputDto.setAuthorId(authorId);
            filterInputDto.setQuestionType(questionType);
            filterInputDto.setQuestionBankId(questionBankId);
            filterInputDto.setPage(safePage);
            filterInputDto.setPageSize(safePageSize);
            log.debug("Filtering questions with input: {}", filterInputDto);

            HttpEntity<QuestionFilterRequestDto> requestEntity = sessionService.createAuthorizedRequest(filterInputDto);

            ResponseEntity<QuestionFilterResponseDto> response = businessApiClient.exchange(filterUrl, HttpMethod.POST, requestEntity, QuestionFilterResponseDto.class);
            QuestionFilterResponseDto filterDto = response.getBody();
            if (filterDto == null) {
                log.error("API returned null for QuestionFilterResponseDto");
                populateQuestionListModelFallback(model, safePage, safePageSize, courseId, type, questionBankId);
                return ControllerSettings.VIEW_QUESTION_LIST;
            }

            populateQuestionListModelFromDto(model, filterDto, safePage, safePageSize, courseId, authorId,
                    questionBankId, type, mcPage, tfPage, errorsPage);
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, loggedInUser);
            return ControllerSettings.VIEW_QUESTION_LIST;
        } catch (RestClientException ex) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(ex, "Could not load questions. Please try again later.");
            log.error("Question list request failed with code={} traceId={}", error.code(), error.traceId(), ex);
            if (error.code() == ApiErrorCode.AUTHENTICATION_REQUIRED) {
                sessionService.invalidateCurrentSession();
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            populateQuestionListModelFallback(model, safePage, safePageSize, courseId, type, questionBankId);
            return ControllerSettings.VIEW_QUESTION_LIST;
        } catch (RuntimeException ex) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(ex, "Could not load questions. Please try again later.");
            log.error("Unexpected question list failure with code={}", error.code(), ex);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            populateQuestionListModelFallback(model, safePage, safePageSize, courseId, type, questionBankId);
            return ControllerSettings.VIEW_QUESTION_LIST;
        }
    }

    private QuestionType getQuestionTypeFromString(String type) {
        if (type != null) {
            if (type.equalsIgnoreCase("TRUEFALSE")) type = "TRUEFALSE";
            if (type.equalsIgnoreCase("MULTICHOICE")) type = "MULTICHOICE";

            try {
                return QuestionType.valueOf(type.toUpperCase());
            } catch (IllegalArgumentException e) {
                log.warn("Invalid question type provided: {}", type);
                return null;
            }
        }
        return null;
    }

    @GetMapping("/{id:\\d+}")
    public String getQuestionById(@PathVariable(ControllerSettings.PATH_ID) Long id, @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                                   @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
                                   @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) String courseIdParam,
                                   @RequestParam(value = ControllerSettings.ATTR_AUTHOR_ID, required = false) String authorIdParam,
                                   @RequestParam(value = ControllerSettings.PARAM_TYPE, required = false) String type,
                                   @RequestParam(value = ControllerSettings.ATTR_QUESTION_BANK_ID, required = false) String questionBankIdParam,
                                   @RequestParam(value = ControllerSettings.ATTR_BACK_URL, required = false) String backUrl, Model model) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        Long courseId = parseOptionalLong(courseIdParam, ControllerSettings.ATTR_COURSE_ID);
        Long authorId = parseOptionalLong(authorIdParam, ControllerSettings.ATTR_AUTHOR_ID);
        Long questionBankId = parseOptionalLong(questionBankIdParam, ControllerSettings.ATTR_QUESTION_BANK_ID);

        try {
            QuestionDto question = businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTIONS + "/" + id, HttpMethod.GET, entity, QuestionDto.class).getBody();

            if (question == null || question.getType() == null) {
                log.error(ControllerSettings.LOG_QUESTION_NOT_FOUND, id);
                model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_QUESTION_NOT_FOUND);
                return ControllerSettings.VIEW_QUESTION_LIST;
            }

            QuestionBankDto[] questionBankDtos = fetchAllQuestionBanks(entity);
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANKS, questionBankDtos);

            QuestionNavigationContext navigationContext = buildNavigationContext(page, pageSize, courseId, authorId, type, questionBankId, backUrl);
            String resolvedBackUrl = resolveBackToQuestionsUrl(navigationContext);

            populateQuestionDetailsModelFromDto(model, question);
            model.addAttribute(ControllerSettings.ATTR_BACK_TO_QUESTIONS_URL, resolvedBackUrl);
            model.addAttribute(ControllerSettings.ATTR_QUESTION_EDIT_URL, buildQuestionEditUrl(id, navigationContext));
            model.addAttribute(ControllerSettings.ATTR_QUESTION_DUPLICATES_URL, buildQuestionDuplicatesUrl(id, navigationContext));
            model.addAttribute(ControllerSettings.ATTR_QUESTION_CORRECTION_URL, buildQuestionCorrectionUrl(id, navigationContext));
            model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, courseId);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_AUTHOR_ID, authorId);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_QUESTION_BANK_ID, questionBankId);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_TYPE, type);
            model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, navigationContext.page());
            model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, navigationContext.pageSize());
            return ControllerSettings.VIEW_QUESTION_VIEW;

        } catch (RestClientException ex) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(ex, ControllerSettings.MSG_ERROR_LOADING_QUESTION);
            log.error("Question {} request failed with code={} traceId={}", id, error.code(), error.traceId(), ex);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            return ControllerSettings.VIEW_QUESTION_LIST;
        } catch (RuntimeException ex) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(ex, ControllerSettings.MSG_ERROR_LOADING_QUESTION);
            log.error("Unexpected question {} failure with code={}", id, error.code(), ex);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            return ControllerSettings.VIEW_QUESTION_LIST;
        }
    }

    @PostMapping({"", "/"})
    public String createQuestion(@Valid @ModelAttribute("question") QuestionDto questionDto, BindingResult bindingResult,
                                 @RequestParam(ControllerSettings.PARAM_QUESTION_TYPE) String questionType,
                                 @RequestParam(required = false) Integer page,
                                 @RequestParam(required = false) Integer pageSize,
                                 @RequestParam(required = false) Long contextCourseId,
                                 @RequestParam(required = false) Long contextAuthorId,
                                 @RequestParam(required = false) Long contextQuestionBankId,
                                 @RequestParam(required = false) String contextType,
                                 @RequestParam(required = false) String backUrl,
                                 Model model, RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        boolean isUpdate = questionDto.getId() != null;
        QuestionNavigationContext context = buildNavigationContext(page, pageSize, contextCourseId, contextAuthorId,
                contextType, contextQuestionBankId, backUrl);
        QuestionType requestedType = getQuestionTypeFromString(questionType);
        if (requestedType == null) {
            bindingResult.reject("question.type", "Choose a supported question type.");
            requestedType = QuestionType.MULTICHOICE;
        }
        questionDto.setType(requestedType);
        if (requestedType == QuestionType.TRUEFALSE && !isTrueFalseAnswer(questionDto.getResponse1())) {
            bindingResult.rejectValue("response1", "question.response1", "Choose True or False as the correct answer.");
        }
        if (bindingResult.hasErrors()) {
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, "Please correct the highlighted fields. Your changes have been kept.");
            return renderQuestionEditor(questionDto, context, model);
        }
        deriveTrueFalseWeights(questionDto);
        QuestionDto submitted = new QuestionDto();
        BeanUtils.copyProperties(questionDto, submitted);

        try {
            prepareQuestionForSave(questionDto, questionType, isUpdate);

            QuestionDto savedQuestion = isUpdate ? updateExistingQuestion(questionDto) : createNewQuestion(questionDto);

            if (savedQuestion == null || savedQuestion.getId() == null) {
                throw new IllegalStateException("Failed to save question: API returned null or missing ID");
            }

            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_SUCCESS_MESSAGE,
                    isUpdate ? ControllerSettings.MSG_QUESTION_UPDATED_SUCCESS : ControllerSettings.MSG_QUESTION_CREATED_SUCCESS);

            return "redirect:" + buildQuestionViewUrl(savedQuestion.getId(), context);

        } catch (RuntimeException ex) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(ex, "Could not save the question. Your changes have been kept.");
            log.error("Question save failed with code={} traceId={}", error.code(), error.traceId(), ex);
            if (error.code() == ApiErrorCode.AUTHENTICATION_REQUIRED) {
                sessionService.invalidateCurrentSession();
                redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_SESSION_EXPIRED_LOGIN_AGAIN);
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            BeanUtils.copyProperties(submitted, questionDto);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            return renderQuestionEditor(questionDto, context, model);
        }
    }

    private String renderQuestionEditor(QuestionDto question, QuestionNavigationContext context, Model model) {
        prepareEditorWeights(question, model);
        normalizeTrueFalseAnswerForEditor(question);
        model.addAttribute(ControllerSettings.ATTR_QUESTION, question);
        model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());
        model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, context.courseId());
        model.addAttribute(ControllerSettings.ATTR_SELECTED_AUTHOR_ID, context.authorId());
        model.addAttribute(ControllerSettings.ATTR_SELECTED_QUESTION_BANK_ID, context.questionBankId());
        model.addAttribute(ControllerSettings.ATTR_SELECTED_TYPE, context.type());
        model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, context.page());
        model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, context.pageSize());
        model.addAttribute(ControllerSettings.ATTR_BACK_TO_QUESTIONS_URL, resolveBackToQuestionsUrl(context));
        try {
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANKS, fetchAllQuestionBanks(sessionService.getAuthorizationHeader()));
        } catch (RuntimeException ex) {
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANKS, new QuestionBankDto[0]);
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANKS_ERROR, "Could not load question banks. The existing association and your entered values have been kept.");
        }
        return getQuestionView(question.getType() != null ? question.getType().name() : QuestionType.MULTICHOICE.name());
    }

    /** Unsupported stored weights must never silently select the first allowed value. */
    private void prepareEditorWeights(QuestionDto question, Model model) {
        if (question == null || question.getType() != QuestionType.MULTICHOICE) return;
        var allowed = java.util.Set.of(-100.0, -50.0, 0.0, 25.0, 33.33333, 50.0, 100.0);
        Map<String, Double> unsupported = new LinkedHashMap<>();
        var properties = new BeanWrapperImpl(question);
        for (int i = 1; i <= 4; i++) {
            String field = "weightResponse" + i;
            Double value = (Double) properties.getPropertyValue(field);
            if (value != null && !allowed.contains(value)) {
                unsupported.put(field, value);
                properties.setPropertyValue(field, null);
            }
        }
        model.addAttribute(ControllerSettings.ATTR_STORED_WEIGHT_ERRORS, unsupported);
    }

    /**
     * Prepares question DTO for save/update by setting type, clearing unused fields,
     * setting defaults, and ensuring author exists.
     */
    private void prepareQuestionForSave(QuestionDto questionDto, String questionType, boolean isUpdate) {
        log.info("Preparing question of type: {} (isUpdate: {})", questionType, isUpdate);

        // Set question type
        questionDto.setType(QuestionType.valueOf(questionType.toUpperCase()));

        // Clear multichoice fields for TrueFalse
        if (questionDto.getType() == QuestionType.TRUEFALSE) {
            clearMultichoiceFields(questionDto);
        }

        // Set defaults
        setDefaultValues(questionDto);

        // Validate author (only for new questions)
        if (!isUpdate) {
            ensureAuthorExists(questionDto.getAuthor() != null ? questionDto.getAuthor().getName() : null);
        }
    }

    /**
     * Clears multichoice-specific fields for TrueFalse questions.
     */
    private void clearMultichoiceFields(QuestionDto questionDto) {
        questionDto.setResponse2(null);
        questionDto.setResponse3(null);
        questionDto.setResponse4(null);
        questionDto.setWeightResponse1(null);
        questionDto.setWeightResponse2(null);
        questionDto.setWeightResponse3(null);
        questionDto.setWeightResponse4(null);
    }

    private static void deriveTrueFalseWeights(QuestionDto questionDto) {
        if (questionDto.getType() != QuestionType.TRUEFALSE || questionDto.getResponse1() == null) {
            return;
        }

        String answer = questionDto.getResponse1().trim();
        if ("true".equalsIgnoreCase(answer)) {
            questionDto.setResponse1("True");
            questionDto.setWeightTrue(100.0);
            questionDto.setWeightFalse(0.0);
        } else if ("false".equalsIgnoreCase(answer)) {
            questionDto.setResponse1("False");
            questionDto.setWeightTrue(0.0);
            questionDto.setWeightFalse(100.0);
        }
    }

    private static boolean isTrueFalseAnswer(String value) {
        return value != null && ("true".equalsIgnoreCase(value.trim()) || "false".equalsIgnoreCase(value.trim()));
    }

    private static void normalizeTrueFalseAnswerForEditor(QuestionDto questionDto) {
        if (questionDto == null || questionDto.getType() != QuestionType.TRUEFALSE || questionDto.getResponse1() == null) {
            return;
        }
        String answer = questionDto.getResponse1().trim();
        if ("true".equalsIgnoreCase(answer)) questionDto.setResponse1("True");
        else if ("false".equalsIgnoreCase(answer)) questionDto.setResponse1("False");
    }

    /**
     * Sets default values for author, course, and question_bank if not provided.
     */
    private void setDefaultValues(QuestionDto questionDto) {
        if (questionDto.getAuthor() == null || questionDto.getAuthor().getName() == null || questionDto.getAuthor().getName().isBlank()) {
            questionDto.setAuthor(AuthorSummaryDto.builder()
                    .name(ControllerSettings.DEFAULT_AUTHOR)
                    .initials(ControllerSettings.DEFAULT_AUTHOR)
                    .build());
        }
        if (questionDto.getCourse() == null || questionDto.getCourse().isBlank()) {
            questionDto.setCourse(ControllerSettings.DEFAULT_COURSE);
        }
        if (questionDto.getQuestionBankName() == null || questionDto.getQuestionBankName().isBlank()) {
            questionDto.setQuestionBankName(ControllerSettings.DEFAULT_QUESTION_BANK);
        }
    }

    /**
     * Ensures the author exists in the system, creates default author if not found.
     */
    private void ensureAuthorExists(String authorName) {
        try {
            HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
            String authorLookupUrl = UriComponentsBuilder
                    .fromUriString(apiBaseUrl + ControllerSettings.API_AUTHORS_BY_NAME)
                    .pathSegment(authorName)
                    .build()
                    .encode()
                    .toUriString();
            businessApiClient.exchange(authorLookupUrl, HttpMethod.GET, entity, AuthorDto.class);
        } catch (HttpClientErrorException.NotFound ex) {
            log.info("Author {} not found, creating default author", authorName);
            createDefaultAuthor();
        } catch (RestClientException ex) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(ex, "Unable to verify the author. Please try again later.");
            log.warn("Author lookup failed with code={} traceId={}; aborting save", error.code(), error.traceId(), ex);
            throw new IllegalStateException(error.message(), ex);
        }
    }

    /**
     * Creates the default author in the system.
     */
    private void createDefaultAuthor() {
        AuthorDto newAuthor = new AuthorDto();
        newAuthor.setName(ControllerSettings.DEFAULT_AUTHOR);
        newAuthor.setInitials("MM");

        HttpEntity<AuthorDto> entity = sessionService.createAuthorizedRequest(newAuthor);
        businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_AUTHORS, HttpMethod.POST, entity, AuthorDto.class);
        log.info("Created default author: {}", ControllerSettings.DEFAULT_AUTHOR);
    }

    /**
     * Updates an existing question via API.
     */
    private QuestionDto updateExistingQuestion(QuestionDto questionDto) {
        log.info("Updating question ID: {}", questionDto.getId());
        HttpEntity<QuestionDto> entity = sessionService.createAuthorizedRequest(questionDto);
        ResponseEntity<QuestionDto> response = businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTIONS + "/" + questionDto.getId(), HttpMethod.PUT, entity, QuestionDto.class);
        return response.getBody();
    }

    /**
     * Creates a new question via API.
     */
    private QuestionDto createNewQuestion(QuestionDto questionDto) {
        log.info("Creating new question");
        HttpEntity<QuestionDto> entity = sessionService.createAuthorizedRequest(questionDto);
        ResponseEntity<QuestionDto> response = businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTIONS, HttpMethod.POST, entity, QuestionDto.class);
        return response.getBody();
    }

    @DeleteMapping("/{id}")
    public String deleteQuestion(@PathVariable(ControllerSettings.PATH_ID) Long id, @RequestParam(required = false) Integer page,
                                 @RequestParam(required = false) Integer pageSize,
                                 @RequestParam(required = false) Long contextCourseId,
                                 @RequestParam(required = false) Long contextAuthorId,
                                 @RequestParam(required = false) Long contextQuestionBankId,
                                 @RequestParam(required = false) String contextType,
                                 @RequestParam(required = false) String backUrl,
                                 RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTIONS + "/" + id, HttpMethod.DELETE, entity, Void.class);
        redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_SUCCESS_MESSAGE, ControllerSettings.MSG_QUESTION_DELETED_SUCCESS);
        return "redirect:" + resolveBackToQuestionsUrl(buildNavigationContext(page, pageSize, contextCourseId,
                contextAuthorId, contextType, contextQuestionBankId, backUrl));
    }

    @GetMapping("/add")
    public String addQuestionForm(@RequestParam(ControllerSettings.PARAM_TYPE) String type,
                                  @RequestParam(required = false) Integer page,
                                  @RequestParam(required = false) Integer pageSize,
                                  @RequestParam(required = false) Long courseId,
                                  @RequestParam(required = false) Long authorId,
                                  @RequestParam(required = false) Long questionBankId,
                                  @RequestParam(required = false) String backUrl, Model model) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        QuestionDto question = new QuestionDto();
        question.setAuthor(new AuthorSummaryDto());
        question.setQuestionBankId(questionBankId);
        if (type.equalsIgnoreCase(QuestionType.MULTICHOICE.name())) {
            question.setType(QuestionType.MULTICHOICE);
        } else if (type.equalsIgnoreCase(QuestionType.TRUEFALSE.name())) {
            question.setType(QuestionType.TRUEFALSE);
        }
        return renderQuestionEditor(question, buildNavigationContext(page, pageSize, courseId, authorId,
                type, questionBankId, backUrl), model);
    }

    @GetMapping({ControllerSettings.API_QUESTION_BANKS_GET_BY_ID_AND_AUTHOR_ID})
    public String getQuestionsByAuthorAndQuestionBank(@PathVariable(ControllerSettings.PATH_AUTHOR_ID) Long authorId, @PathVariable(ControllerSettings.PATH_QUESTION_BANK_ID) Long questionBankId,
                                                      @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false, defaultValue = ControllerSettings.DEFAULT_PAGE) Integer page,
                                                      @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize, Model model) {
        log.info("Listing questions by author ID: {} and questionBank ID: {}", authorId, questionBankId);
        return renderQuestionList(page, null, authorId, null, questionBankId, pageSize,
                null, null, null, model);
    }

    @GetMapping("/sample")
    @ResponseBody
    public ResponseEntity<QuestionDto> getSampleQuestion(@RequestParam(value = ControllerSettings.PARAM_TYPE, defaultValue = "MULTICHOICE") String type) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED).build();
        }

        try {
            HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
            String sampleUrl = UriComponentsBuilder
                    .fromUriString(apiBaseUrl + ControllerSettings.API_QUESTIONS + ControllerSettings.API_QUESTION_SAMPLE)
                    .queryParam("type", type)
                    .toUriString();

            ResponseEntity<QuestionDto> response = businessApiClient.exchange(sampleUrl, HttpMethod.GET, entity, QuestionDto.class);
            return ResponseEntity.status(response.getStatusCode()).body(response.getBody());
        } catch (HttpClientErrorException ex) {
            log.warn("Failed to load sample question for type {}: {}", type, ex.getStatusCode());
            return ResponseEntity.status(ex.getStatusCode()).build();
        } catch (Exception ex) {
            log.error("Unexpected error while loading sample question for type {}", type, ex);
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/{id}/edit")
    public String editQuestion(@PathVariable(ControllerSettings.PATH_ID) Long id, @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                               @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
                               @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) String courseIdParam,
                               @RequestParam(value = ControllerSettings.ATTR_AUTHOR_ID, required = false) String authorIdParam,
                               @RequestParam(value = ControllerSettings.PARAM_TYPE, required = false) String type,
                               @RequestParam(value = ControllerSettings.ATTR_QUESTION_BANK_ID, required = false) String questionBankIdParam,
                                @RequestParam(value = ControllerSettings.ATTR_BACK_URL, required = false) String backUrl, Model model) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
        Object loggedInUser = sessionService.getLoggedInUser();
        Long courseId = parseOptionalLong(courseIdParam, ControllerSettings.ATTR_COURSE_ID);
        Long authorId = parseOptionalLong(authorIdParam, ControllerSettings.ATTR_AUTHOR_ID);
        Long questionBankId = parseOptionalLong(questionBankIdParam, ControllerSettings.ATTR_QUESTION_BANK_ID);

        try {
            QuestionDto question = businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTIONS + "/" + id, HttpMethod.GET, entity, QuestionDto.class).getBody();
            AuthorDto[] authors = businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_AUTHORS, HttpMethod.GET, entity, AuthorDto[].class).getBody();
            QuestionBankDto[] questionBankDtos = businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTION_BANKS, HttpMethod.GET, entity, QuestionBankDto[].class).getBody();
            prepareEditorWeights(question, model);
            model.addAttribute(ControllerSettings.ATTR_QUESTION, question);
            model.addAttribute(ControllerSettings.ATTR_AUTHORS, authors);
            model.addAttribute(ControllerSettings.ATTR_QUESTION_BANKS, questionBankDtos);
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, loggedInUser);
            QuestionNavigationContext navigationContext = buildNavigationContext(page, pageSize, courseId, authorId, type, questionBankId, backUrl);
            model.addAttribute(ControllerSettings.ATTR_BACK_TO_QUESTIONS_URL, resolveBackToQuestionsUrl(navigationContext));
            model.addAttribute(ControllerSettings.ATTR_QUESTION_DUPLICATES_URL, buildQuestionDuplicatesUrl(id, navigationContext));
            model.addAttribute(ControllerSettings.ATTR_QUESTION_CORRECTION_URL, buildQuestionCorrectionUrl(id, navigationContext));
            model.addAttribute(ControllerSettings.ATTR_QUESTION_VIEW_URL, buildQuestionViewUrl(id, navigationContext));
            model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, courseId);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_AUTHOR_ID, authorId);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_QUESTION_BANK_ID, questionBankId);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_TYPE, type);
            model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, navigationContext.page());
            model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, navigationContext.pageSize());
            String typeName = (question != null && question.getType() != null) ? question.getType().name() : QuestionType.MULTICHOICE.name();
            return getQuestionView(typeName);
        } catch (HttpClientErrorException.Forbidden ex) {
            log.error("403 Forbidden: Token expired");
            sessionService.invalidateCurrentSession();
            return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
        } catch (Exception e) {
            log.error("Error loading question {} for edit", id, e);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_UNABLE_LOAD_QUESTION_FOR_EDIT);
            return ControllerSettings.VIEW_QUESTION_LIST;
        }
    }

    @GetMapping("/{id:\\d+}" + ControllerSettings.API_QUESTION_DUPLICATES)
    public String showQuestionDuplicates(@PathVariable(ControllerSettings.PATH_ID) Long id, @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                                         @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
                                         @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) String courseIdParam,
                                         @RequestParam(value = ControllerSettings.ATTR_AUTHOR_ID, required = false) String authorIdParam,
                                         @RequestParam(value = ControllerSettings.PARAM_TYPE, required = false) String type,
                                         @RequestParam(value = ControllerSettings.ATTR_QUESTION_BANK_ID, required = false) String questionBankIdParam,
                                         @RequestParam(value = ControllerSettings.ATTR_BACK_URL, required = false) String backUrl, Model model) {
        log.info("Loading duplicates for question id {}", id);
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        try {
            Long courseId = parseOptionalLong(courseIdParam, ControllerSettings.ATTR_COURSE_ID);
            Long authorId = parseOptionalLong(authorIdParam, ControllerSettings.ATTR_AUTHOR_ID);
            Long questionBankId = parseOptionalLong(questionBankIdParam, ControllerSettings.ATTR_QUESTION_BANK_ID);
            HttpEntity<Void> entity = sessionService.getAuthorizationHeader();
            QuestionDto question = businessApiClient.exchange(
                    apiBaseUrl + ControllerSettings.API_QUESTIONS + "/" + id + "/duplicates", HttpMethod.GET, entity,
                    QuestionDto.class
            ).getBody();

            log.info("Loaded question id {}, with no of duplicates {}", id,
                     question != null ? question.getDuplicates().size() : "N/A");

            if (question == null) {
                model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_QUESTION_NOT_FOUND);
                return ControllerSettings.VIEW_QUESTION_LIST;
            }

            QuestionNavigationContext navigationContext = buildNavigationContext(page, pageSize, courseId, authorId, type, questionBankId, backUrl);
            String resolvedBackUrl = resolveBackToQuestionsUrl(navigationContext);

            List<?> allDuplicates = question.getDuplicates() != null ? question.getDuplicates() : new ArrayList<>();
            PaginationResult<?> pageResult = PaginationSupport.paginate(allDuplicates, navigationContext.page(), navigationContext.pageSize());
            int totalElements = Math.toIntExact(pageResult.totalElements());
            int pageSizeValue = pageResult.pageSize();
            int totalPages = pageResult.totalPages();
            int currentPage = pageResult.page();
            List<?> pagedDuplicates = pageResult.items();

            model.addAttribute(ControllerSettings.ATTR_QUESTION, question);
            model.addAttribute(ControllerSettings.ATTR_DUPLICATES, pagedDuplicates);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, courseId);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_QUESTION_BANK_ID, questionBankId);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_AUTHOR_ID, authorId);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_TYPE, type);
            model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, currentPage);
            model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, pageSizeValue);
            model.addAttribute(ControllerSettings.ATTR_TOTAL_PAGES, totalPages);
            model.addAttribute(ControllerSettings.ATTR_TOTAL_ELEMENTS, (long) totalElements);
            Map<String, Object> duplicateFilters = new LinkedHashMap<>();
            duplicateFilters.put("courseId", courseId);
            duplicateFilters.put("questionBankId", questionBankId);
            duplicateFilters.put("authorId", authorId);
            duplicateFilters.put("type", type);
            duplicateFilters.put("backUrl", resolvedBackUrl);
            model.addAttribute(ControllerSettings.ATTR_PAGINATION, PaginationView.of(
                    "/questions/" + id + "/duplicates", currentPage, pageSizeValue, totalPages, totalElements, duplicateFilters));
            model.addAttribute(ControllerSettings.ATTR_BACK_TO_QUESTIONS_URL, resolvedBackUrl);
            model.addAttribute(ControllerSettings.ATTR_QUESTION_VIEW_URL, buildQuestionViewUrl(id, navigationContext));
            model.addAttribute(ControllerSettings.ATTR_QUESTION_CORRECTION_URL, buildQuestionCorrectionUrl(id, navigationContext));
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());
            log.debug("Duplicates pagination for question {}: requestedPage={}, normalizedPage={}, pageSize={}, totalElements={}, totalPages={}",
                    id, page, currentPage, pageSizeValue, totalElements, totalPages);
            return ControllerSettings.VIEW_QUESTION_DUPLICATES;
        } catch (HttpClientErrorException.Unauthorized ex) {
            sessionService.invalidateCurrentSession();
            return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
        } catch (HttpClientErrorException.Forbidden ex) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(ex, ControllerSettings.MSG_UNABLE_LOAD_DUPLICATES);
            if (error.code() == ApiErrorCode.AUTHENTICATION_REQUIRED) {
                sessionService.invalidateCurrentSession();
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
            return ControllerSettings.VIEW_QUESTION_LIST;
        } catch (HttpClientErrorException.NotFound ex) {
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_QUESTION_NOT_FOUND);
            return ControllerSettings.VIEW_QUESTION_LIST;
        } catch (Exception ex) {
            log.error("Error loading duplicates for question {}", id, ex);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_UNABLE_LOAD_DUPLICATES);
            return ControllerSettings.VIEW_QUESTION_LIST;
        }
    }

    @PostMapping(ControllerSettings.API_QUESTION_BANKS_DUPLICATES_REMOVE_BY_ID)
    public String removeSelectedDuplicates(@PathVariable(ControllerSettings.PATH_ID) Long id,
                                           @RequestParam(value = ControllerSettings.ATTR_DUPLICATE_QUESTION_IDS, required = false) List<Long> duplicateQuestionIds,
                                           @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                                           @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
                                           @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) String courseIdParam,
                                           @RequestParam(value = ControllerSettings.ATTR_AUTHOR_ID, required = false) String authorIdParam,
                                           @RequestParam(value = ControllerSettings.PARAM_TYPE, required = false) String type,
                                           @RequestParam(value = ControllerSettings.ATTR_QUESTION_BANK_ID, required = false) String questionBankIdParam,
                                           @RequestParam(value = ControllerSettings.ATTR_BACK_URL, required = false) String backUrl,
                                           RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        Long courseId = parseOptionalLong(courseIdParam, ControllerSettings.ATTR_COURSE_ID);
        Long authorId = parseOptionalLong(authorIdParam, ControllerSettings.ATTR_AUTHOR_ID);
        Long questionBankId = parseOptionalLong(questionBankIdParam, ControllerSettings.ATTR_QUESTION_BANK_ID);

        if (duplicateQuestionIds == null || duplicateQuestionIds.isEmpty()) {
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_SELECT_AT_LEAST_ONE_DUPLICATE);
            QuestionNavigationContext navigationContext = buildNavigationContext(page, pageSize, courseId, authorId, type, questionBankId, backUrl);
            return buildQuestionDuplicatesRedirectUrl(id, navigationContext);
        }

        log.info("Removing {} selected duplicates for question {}", duplicateQuestionIds.size(), id);
        try {
            DuplicateUnlinkRequestDto selectionDto = new DuplicateUnlinkRequestDto();
            selectionDto.setDuplicateQuestionIds(duplicateQuestionIds);
            HttpEntity<DuplicateUnlinkRequestDto> entity = sessionService.createAuthorizedRequest(selectionDto);
            businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTIONS + "/" + id + ControllerSettings.API_QUESTION_DUPLICATES_REMOVE, HttpMethod.POST, entity, Void.class);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_SUCCESS_MESSAGE, ControllerSettings.MSG_DUPLICATES_REMOVED_SUCCESS);
        } catch (HttpClientErrorException.Unauthorized ex) {
            sessionService.invalidateCurrentSession();
            return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
        } catch (HttpClientErrorException.Forbidden ex) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(ex, ControllerSettings.MSG_DUPLICATES_REMOVED_FAILED);
            if (error.code() == ApiErrorCode.AUTHENTICATION_REQUIRED) {
                sessionService.invalidateCurrentSession();
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
        } catch (HttpClientErrorException.NotFound ex) {
            log.warn("Question not found while removing selected duplicates: {}", id);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_QUESTION_NOT_FOUND);
        } catch (Exception ex) {
            log.error("Error removing duplicates for question {}", id, ex);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_DUPLICATES_REMOVED_FAILED);
        }

        QuestionNavigationContext navigationContext = buildNavigationContext(page, pageSize, courseId, authorId, type, questionBankId, backUrl);
        return buildQuestionDuplicatesRedirectUrl(id, navigationContext);
    }

    @PostMapping(ControllerSettings.API_QUESTION_BANKS_DUPLICATES_REMOVE_ALL_BY_ID)
    public String removeAllDuplicates(@PathVariable(ControllerSettings.PATH_ID) Long id,
                                      @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                                      @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize,
                                      @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) String courseIdParam,
                                      @RequestParam(value = ControllerSettings.ATTR_AUTHOR_ID, required = false) String authorIdParam,
                                      @RequestParam(value = ControllerSettings.PARAM_TYPE, required = false) String type,
                                      @RequestParam(value = ControllerSettings.ATTR_QUESTION_BANK_ID, required = false) String questionBankIdParam,
                                      @RequestParam(value = ControllerSettings.ATTR_BACK_URL, required = false) String backUrl,
                                      RedirectAttributes redirectAttributes) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        Long courseId = parseOptionalLong(courseIdParam, ControllerSettings.ATTR_COURSE_ID);
        Long authorId = parseOptionalLong(authorIdParam, ControllerSettings.ATTR_AUTHOR_ID);
        Long questionBankId = parseOptionalLong(questionBankIdParam, ControllerSettings.ATTR_QUESTION_BANK_ID);

        log.info("Removing all duplicates for question {}", id);
        try {
            HttpEntity<Void> entity = sessionService.createAuthorizedRequest();
            businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTIONS + "/" + id + ControllerSettings.API_QUESTION_DUPLICATES_REMOVE_ALL, HttpMethod.POST, entity, Void.class);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_SUCCESS_MESSAGE, ControllerSettings.MSG_ALL_DUPLICATES_REMOVED_SUCCESS);
            log.info("Successfully removed all duplicates for question {}", id);
        } catch (HttpClientErrorException.Unauthorized ex) {
            sessionService.invalidateCurrentSession();
            return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
        } catch (HttpClientErrorException.Forbidden ex) {
            ApiErrorTranslator.UiError error = errorTranslator.translate(ex, ControllerSettings.MSG_ALL_DUPLICATES_REMOVED_FAILED);
            if (error.code() == com.unitbv.myquiz.error.contract.ApiErrorCode.AUTHENTICATION_REQUIRED) {
                sessionService.invalidateCurrentSession();
                return ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN;
            }
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, error.message());
        } catch (HttpClientErrorException.NotFound ex) {
            log.warn("Question not found while removing all duplicates: {}", id);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_QUESTION_NOT_FOUND);
        } catch (Exception ex) {
            log.error("Error removing all duplicates for question {}", id, ex);
            redirectAttributes.addFlashAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_ALL_DUPLICATES_REMOVED_FAILED);
        }

        QuestionNavigationContext navigationContext = buildNavigationContext(page, pageSize, courseId, authorId, type, questionBankId, backUrl);
        return buildQuestionDuplicatesRedirectUrl(id, navigationContext);
    }


    @GetMapping("/{id:\\d+}" + ControllerSettings.API_QUESTION_CORRECTION)
    public String showQuestionCorrection(@PathVariable(ControllerSettings.PATH_ID) Long questionId, @RequestParam(value = ControllerSettings.ATTR_PAGE_NUMBER, required = false) Integer page,
                                         @RequestParam(value = ControllerSettings.ATTR_PAGE_SIZE, required = false) Integer pageSize, @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) String courseIdParam,
                                         @RequestParam(value = ControllerSettings.ATTR_AUTHOR_ID, required = false) String authorIdParam, @RequestParam(value = ControllerSettings.PARAM_TYPE, required = false) String type,
                                          @RequestParam(value = ControllerSettings.ATTR_QUESTION_BANK_ID, required = false) String questionBankIdParam,
                                          @RequestParam(value = ControllerSettings.ATTR_BACK_URL, required = false) String backUrl, Model model) {
        log.info("Showing question correction page, questionId: {}", questionId);
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) return redirect;

        try {
            Long courseId = parseOptionalLong(courseIdParam, ControllerSettings.ATTR_COURSE_ID);
            Long authorId = parseOptionalLong(authorIdParam, ControllerSettings.ATTR_AUTHOR_ID);
            Long questionBankId = parseOptionalLong(questionBankIdParam, ControllerSettings.ATTR_QUESTION_BANK_ID);
            HttpEntity<Void> entity = sessionService.getAuthorizationHeader();

            QuestionDto question = businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTIONS + "/" + questionId, HttpMethod.GET, entity, QuestionDto.class).getBody();

            if (question == null) {
                log.error(ControllerSettings.LOG_QUESTION_NOT_FOUND, questionId);
                model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_QUESTION_NOT_FOUND_WITH_ID_PREFIX + questionId);
                return ControllerSettings.VIEW_QUESTION_CORRECTION;
            }

            QuestionCorrectionDto correctionDto = new QuestionCorrectionDto();
            correctionDto.setOriginalQuestion(question);
            correctionDto.setLanguage(ControllerSettings.DEFAULT_CORRECTION_LANGUAGE);
            model.addAttribute(ControllerSettings.ATTR_CORRECTION_DTO, correctionDto);
            QuestionNavigationContext navigationContext = buildNavigationContext(page, pageSize, courseId, authorId, type, questionBankId, backUrl);
            model.addAttribute(ControllerSettings.ATTR_BACK_TO_QUESTIONS_URL, resolveBackToQuestionsUrl(navigationContext));
            model.addAttribute(ControllerSettings.ATTR_QUESTION_VIEW_URL, buildQuestionViewUrl(questionId, navigationContext));
            model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, courseId);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_AUTHOR_ID, authorId);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_QUESTION_BANK_ID, questionBankId);
            model.addAttribute(ControllerSettings.ATTR_SELECTED_TYPE, type);
            model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, navigationContext.page());
            model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, navigationContext.pageSize());
            model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());

            return ControllerSettings.VIEW_QUESTION_CORRECTION;

        } catch (HttpClientErrorException.NotFound ex) {
            log.error(ControllerSettings.LOG_QUESTION_NOT_FOUND, questionId);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_QUESTION_NOT_FOUND);
            return ControllerSettings.VIEW_QUESTION_LIST;
        } catch (Exception ex) {
            log.error(ControllerSettings.MSG_ERROR_LOADING_QUESTION + " {}", questionId, ex);
            model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_ERROR_LOADING_QUESTION);
            return ControllerSettings.VIEW_QUESTION_LIST;
        }
    }

    @PostMapping("/{id:\\d+}" + ControllerSettings.API_QUESTION_CORRECTION_GRAMMAR)
    @ResponseBody
    public ResponseEntity<QuestionCorrectionDto> correctGrammar(@PathVariable(ControllerSettings.PATH_ID) Long id, @Valid @RequestBody QuestionCorrectionDto correctionDto) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            log.warn("Invalid session during grammar correction for question {}", id);
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED).build();
        }

        try {
            log.info("Processing grammar correction request for question {} via ThyQuestionController", id);
            QuestionCorrectionDto result = correctionService.correctGrammar(correctionDto);
            return ResponseEntity.ok(result);
        } catch (QuestionCorrectionService.CorrectionServiceException e) {
            log.error(ControllerSettings.LOG_CORRECTION_SERVICE_ERROR, id, e.getMessage());
            return ResponseEntity.status(resolveCorrectionErrorStatus(e)).build();
        } catch (Exception e) {
            log.error("Unexpected error correcting grammar for question {}", id, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/{id:\\d+}" + ControllerSettings.API_QUESTION_CORRECTION_IMPROVE)
    @ResponseBody
    public ResponseEntity<QuestionCorrectionDto> improveQuestion(@PathVariable(ControllerSettings.PATH_ID) Long id, @Valid @RequestBody QuestionCorrectionDto correctionDto) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            log.warn("Invalid session during question improvement for question {}", id);
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED).build();
        }

        try {
            log.info("Processing question improvement request for question {} via ThyQuestionController", id);
            QuestionCorrectionDto result = correctionService.improveQuestion(correctionDto);
            return ResponseEntity.ok(result);
        } catch (QuestionCorrectionService.CorrectionServiceException e) {
            log.error(ControllerSettings.LOG_CORRECTION_SERVICE_ERROR, id, e.getMessage());
            return ResponseEntity.status(resolveCorrectionErrorStatus(e)).build();
        } catch (Exception e) {
            log.error("Unexpected error improving question {}", id, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/{id:\\d+}" + ControllerSettings.API_QUESTION_CORRECTION_ALTERNATIVES)
    @ResponseBody
    public ResponseEntity<java.util.Map<String, String>> generateAlternatives(@PathVariable(ControllerSettings.PATH_ID) Long id, @Valid @RequestBody QuestionCorrectionDto correctionDto) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            log.warn("Invalid session during generate alternatives for question {}", id);
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED).build();
        }

        try {
            log.info("Processing generate alternatives request for question {} via ThyQuestionController", id);
            String alternatives = correctionService.generateAlternatives(correctionDto);
            java.util.Map<String, String> response = new java.util.HashMap<>();
            response.put(ControllerSettings.RESPONSE_KEY_ALTERNATIVES, alternatives);
            response.put(ControllerSettings.RESPONSE_KEY_STATUS, ControllerSettings.RESPONSE_VALUE_SUCCESS);
            return ResponseEntity.ok(response);
        } catch (QuestionCorrectionService.CorrectionServiceException e) {
            log.error(ControllerSettings.LOG_CORRECTION_SERVICE_ERROR, id, e.getMessage());
            return ResponseEntity.status(resolveCorrectionErrorStatus(e)).build();
        } catch (Exception e) {
            log.error("Unexpected error generating alternatives for question {}", id, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/{id:\\d+}" + ControllerSettings.API_QUESTION_CORRECTION_EXPLANATION)
    @ResponseBody
    public ResponseEntity<java.util.Map<String, String>> explainAnswer(@PathVariable(ControllerSettings.PATH_ID) Long id, @Valid @RequestBody QuestionCorrectionDto correctionDto) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            log.warn("Invalid session during explain answer for question {}", id);
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED).build();
        }

        try {
            log.info("Processing explain answer request for question {} via ThyQuestionController", id);
            String explanation = correctionService.explainAnswer(correctionDto);
            java.util.Map<String, String> response = new java.util.HashMap<>();
            response.put(ControllerSettings.RESPONSE_KEY_EXPLANATION, explanation);
            response.put(ControllerSettings.RESPONSE_KEY_STATUS, ControllerSettings.RESPONSE_VALUE_SUCCESS);
            return ResponseEntity.ok(response);
        } catch (QuestionCorrectionService.CorrectionServiceException e) {
            log.error(ControllerSettings.LOG_CORRECTION_SERVICE_ERROR, id, e.getMessage());
            return ResponseEntity.status(resolveCorrectionErrorStatus(e)).build();
        } catch (Exception e) {
            log.error("Unexpected error explaining answer for question {}", id, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/{id:\\d+}" + ControllerSettings.API_QUESTION_CORRECTION_SAVE)
    @ResponseBody
    public ResponseEntity<QuestionDto> saveImprovedQuestion(@PathVariable(ControllerSettings.PATH_ID) Long id, @Valid @RequestBody QuestionCorrectionDto correctionDto) {
        String redirect = sessionService.validateSessionOrRedirect();
        if (redirect != null) {
            log.warn("Invalid session during save improved question for question {}", id);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        try {
            log.info("Saving improved question {} via ThyQuestionController", id);

            // Get the modified question from the correction DTO
            QuestionDto modifiedQuestion = correctionDto.getModifiedQuestion();

            if (modifiedQuestion == null) {
                log.error("Modified question is null in correction DTO");
                return ResponseEntity.badRequest().build();
            }

            // Ensure the ID matches
            modifiedQuestion.setId(id);

            // Call API to update the question
            HttpEntity<QuestionDto> entity = sessionService.createAuthorizedRequest(modifiedQuestion);
            ResponseEntity<QuestionDto> response = businessApiClient.exchange(apiBaseUrl + ControllerSettings.API_QUESTIONS + "/" + id, HttpMethod.PUT, entity, QuestionDto.class);

            log.info("Question {} successfully updated with improved data", id);
            return response;

        } catch (HttpClientErrorException e) {
            log.error("Error saving improved question {}: {} - {}", id, e.getStatusCode(), e.getResponseBodyAsString());
            return ResponseEntity.status(e.getStatusCode()).build();
        } catch (Exception e) {
            log.error("Error saving improved question {}", id, e);
            return ResponseEntity.internalServerError().build();
        }
    }


    /**
     * Populates model with question details from DTO (for single question view)
     * Similar to populateAuthorDetailsModelFromDto in ThyAuthorController
     */
    private void populateQuestionDetailsModelFromDto(Model model, QuestionDto question) {
        model.addAttribute(ControllerSettings.ATTR_QUESTION, question);
        model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());
    }

    private QuestionBankDto[] fetchAllQuestionBanks(HttpEntity<Void> entity) {
        QuestionBankDto[] questionBankDtos = businessApiClient.exchange(
                apiBaseUrl + ControllerSettings.API_QUESTION_BANKS,
                HttpMethod.GET,
                entity,
                QuestionBankDto[].class).getBody();
        if (questionBankDtos == null) {
            throw new IllegalStateException("Question bank API returned an empty response body");
        }
        return questionBankDtos;
    }

    /**
     * Populates model with question list data from filter DTO.
     * Ensures all required filter dropdown data is included.
     */
    private void populateQuestionListModelFromDto(
            Model model,
            QuestionFilterResponseDto filterDto, Integer page, Integer pageSize, Long courseId, Long authorId,
            Long questionBankId, String type, Integer mcPage, Integer tfPage, Integer errorsPage) {
        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        int currentPage = filterDto.getPage() != null ? filterDto.getPage() : pagination.page();
        int effectivePageSize = filterDto.getPageSize() != null ? filterDto.getPageSize() : pagination.pageSize();

        // Questions and pagination
        model.addAttribute(ControllerSettings.ATTR_QUESTIONS, filterDto.getQuestions() != null ? filterDto.getQuestions() : new ArrayList<>());
        model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, currentPage);
        model.addAttribute(ControllerSettings.ATTR_TOTAL_PAGES, filterDto.getTotalPages() != null ? filterDto.getTotalPages() : 1);
        model.addAttribute(ControllerSettings.ATTR_TOTAL_ELEMENTS, filterDto.getTotalElements() != null ? filterDto.getTotalElements() : 0);
        model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, effectivePageSize);

        addQuestionBankSecondaryPagination(model, filterDto.getSelectedQuestionBank(), page, effectivePageSize,
                courseId, authorId, questionBankId, type, mcPage, tfPage, errorsPage);

        // Filter selections
        model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE, filterDto.getSelectedCourse());
        model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, filterDto.getSelectedCourseId());
        model.addAttribute(ControllerSettings.ATTR_SELECTED_AUTHOR_ID, filterDto.getSelectedAuthorId());
        model.addAttribute(ControllerSettings.ATTR_SELECTED_QUESTION_BANK_ID, filterDto.getSelectedQuestionBankId());
        model.addAttribute(ControllerSettings.ATTR_SELECTED_TYPE, type);

        // Filter dropdowns (from service)
        model.addAttribute(ControllerSettings.ATTR_COURSES, filterDto.getAllCourses() != null ? filterDto.getAllCourses() : new ArrayList<>());
        model.addAttribute(ControllerSettings.ATTR_AUTHORS, filterDto.getAuthors() != null ? filterDto.getAuthors() : new ArrayList<>());
        model.addAttribute(ControllerSettings.ATTR_QUESTION_BANKS, filterDto.getQuestionBanks() != null ? filterDto.getQuestionBanks() : new ArrayList<>());
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("courseId", filterDto.getSelectedCourseId() != null ? filterDto.getSelectedCourseId() : courseId);
        filters.put("questionBankId", filterDto.getSelectedQuestionBankId() != null ? filterDto.getSelectedQuestionBankId() : questionBankId);
        filters.put("authorId", filterDto.getSelectedAuthorId() != null ? filterDto.getSelectedAuthorId() : authorId);
        filters.put("type", type);
        model.addAttribute(ControllerSettings.ATTR_PAGINATION, PaginationView.of(
                "/questions", currentPage, effectivePageSize,
                filterDto.getTotalPages() != null ? filterDto.getTotalPages() : 0,
                filterDto.getTotalElements() != null ? filterDto.getTotalElements() : 0L, filters));
    }

    private void addQuestionBankSecondaryPagination(
            Model model, QuestionBankDto questionBank, Integer parentPage, Integer parentPageSize,
            Long courseId, Long authorId, Long questionBankId, String type,
            Integer mcPage, Integer tfPage, Integer errorsPage) {
        List<QuestionDto> multipleChoiceQuestions = questionBank != null && questionBank.getQuestionsMultichoice() != null
                ? questionBank.getQuestionsMultichoice() : List.of();
        List<QuestionDto> trueFalseQuestions = questionBank != null && questionBank.getQuestionsTruefalse() != null
                ? questionBank.getQuestionsTruefalse() : List.of();
        List<QuestionErrorDto> authorErrors = questionBank != null && questionBank.getQuestionErrorDtos() != null
                ? questionBank.getQuestionErrorDtos() : List.of();

        PaginationResult<QuestionDto> mcResult = PaginationSupport.paginate(multipleChoiceQuestions, mcPage, parentPageSize);
        PaginationResult<QuestionDto> tfResult = PaginationSupport.paginate(trueFalseQuestions, tfPage, parentPageSize);
        PaginationResult<QuestionErrorDto> errorsResult = PaginationSupport.paginate(authorErrors, errorsPage, parentPageSize);

        model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_QUESTIONS_MC, mcResult.items());
        model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_QUESTIONS_TF, tfResult.items());
        model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_AUTHOR_ERRORS, errorsResult.items());

        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put(ControllerSettings.ATTR_PAGE_NUMBER, parentPage);
        filters.put("courseId", courseId);
        filters.put("questionBankId", questionBankId);
        filters.put("authorId", authorId);
        filters.put("type", type);
        filters.put("mcPage", mcPage);
        filters.put("tfPage", tfPage);
        filters.put("errorsPage", errorsPage);

        model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_MC_PAGINATION, toPaginationView(
                "/questions", "mcPage", parentPageSize, mcResult, filters));
        model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_TF_PAGINATION, toPaginationView(
                "/questions", "tfPage", parentPageSize, tfResult, filters));
        model.addAttribute(ControllerSettings.ATTR_QUESTION_BANK_ERRORS_PAGINATION, toPaginationView(
                "/questions", "errorsPage", parentPageSize, errorsResult, filters));
    }

    private <T> PaginationView toPaginationView(String path, String pageParam, int requestedPageSize,
                                                 PaginationResult<T> result, Map<String, ?> filters) {
        return PaginationView.of(path, pageParam, ControllerSettings.ATTR_PAGE_SIZE,
                result.page(), result.pageSize(), result.totalPages(), result.totalElements(), filters);
    }

    /**
     * Populates model with fallback/error state for question list
     */
    private void populateQuestionListModelFallback(Model model, Integer page, Integer pageSize, Long courseId, String type, Long questionBankId) {
        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        model.addAttribute(ControllerSettings.ATTR_QUESTIONS, new QuestionDto[0]);
        model.addAttribute(ControllerSettings.ATTR_AUTHORS, new ArrayList<>());
        model.addAttribute(ControllerSettings.ATTR_QUESTION_BANKS, new ArrayList<>());
        model.addAttribute(ControllerSettings.ATTR_LOGGED_IN_USER, sessionService.getLoggedInUser());
        model.addAttribute(ControllerSettings.ATTR_ERROR_MESSAGE, ControllerSettings.MSG_UNEXPECTED_ERROR_RETRY_LATER);
        model.addAttribute(ControllerSettings.ATTR_CURRENT_PAGE, pagination.page());
        model.addAttribute(ControllerSettings.ATTR_TOTAL_PAGES, 1);
        model.addAttribute(ControllerSettings.ATTR_TOTAL_ELEMENTS, 0);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_COURSE_ID, courseId);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_AUTHOR_ID, null);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_QUESTION_BANK_ID, questionBankId);
        model.addAttribute(ControllerSettings.ATTR_SELECTED_TYPE, type);
        model.addAttribute(ControllerSettings.ATTR_PAGE_SIZE, pagination.pageSize());
        model.addAttribute(ControllerSettings.ATTR_COURSES, new ArrayList<>());
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("courseId", courseId);
        filters.put("questionBankId", questionBankId);
        filters.put("type", type);
        model.addAttribute(ControllerSettings.ATTR_PAGINATION, PaginationView.of(
                "/questions", pagination.page(), pagination.pageSize(), 0, 0, filters));
    }

    private String buildQuestionsBackUrl(Integer page, Integer pageSize, Long courseId, Long authorId, String type, Long questionBankId) {
        StringBuilder url = new StringBuilder("/questions");
        String separator = "?";

        if (courseId != null) {
            url.append(separator).append(ControllerSettings.ATTR_COURSE_ID).append("=").append(courseId);
            separator = "&";
        }
        if (questionBankId != null) {
            url.append(separator).append(ControllerSettings.ATTR_QUESTION_BANK_ID).append("=").append(questionBankId);
            separator = "&";
        }
        if (authorId != null) {
            url.append(separator).append("authorId=").append(authorId);
            separator = "&";
        }
        if (type != null && !type.isBlank()) {
            url.append(separator).append("type=").append(URLEncoder.encode(type.trim(), StandardCharsets.UTF_8));
            separator = "&";
        }
        if (page != null && page > 0) {
            url.append(separator).append("page=").append(page);
            separator = "&";
        }
        if (pageSize != null && pageSize > 0) {
            url.append(separator).append("pageSize=").append(pageSize);
        }

        return url.toString();
    }

    private String buildQuestionEditUrl(Long questionId, QuestionNavigationContext navigationContext) {
        String base = ControllerSettings.QUESTIONS_PATH_PREFIX + questionId + ControllerSettings.API_QUESTION_EDIT;
        return appendQuestionContext(base, navigationContext);
    }

    private String buildQuestionViewUrl(Long questionId, QuestionNavigationContext navigationContext) {
        String base = ControllerSettings.QUESTIONS_PATH_PREFIX + questionId;
        return appendQuestionContext(base, navigationContext);
    }

    private String buildQuestionDuplicatesUrl(Long questionId, QuestionNavigationContext navigationContext) {
        String base = ControllerSettings.QUESTIONS_PATH_PREFIX + questionId + ControllerSettings.API_QUESTION_DUPLICATES;
        return appendQuestionContext(base, navigationContext);
    }

    private String buildQuestionDuplicatesRedirectUrl(Long questionId, QuestionNavigationContext navigationContext) {
        return "redirect:" + buildQuestionDuplicatesUrl(questionId, navigationContext);
    }

    private String buildQuestionCorrectionUrl(Long questionId, QuestionNavigationContext navigationContext) {
        String base = ControllerSettings.QUESTIONS_PATH_PREFIX + questionId + ControllerSettings.API_QUESTION_CORRECTION;
        return appendQuestionContext(base, navigationContext);
    }

    private Long parseOptionalLong(String value, String paramName) {
        if (value == null || value.isBlank()) {
            return null;
        }

        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid value for request parameter '" + paramName + "': " + value, ex);
        }
    }

    private QuestionNavigationContext buildNavigationContext(Integer page, Integer pageSize, Long courseId, Long authorId,
                                                             String type, Long questionBankId, String backUrl) {
        PaginationParams pagination = PaginationSupport.normalize(page, pageSize);
        return new QuestionNavigationContext(pagination.page(), pagination.pageSize(), courseId, authorId, type, questionBankId, backUrl);
    }

    private HttpStatus resolveCorrectionErrorStatus(QuestionCorrectionService.CorrectionServiceException e) {
        Throwable cause = e.getCause();
        if (cause instanceof HttpClientErrorException httpClientErrorException) {
            return HttpStatus.valueOf(httpClientErrorException.getStatusCode().value());
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }

    private String appendQuestionListContext(String baseUrl, Integer page, Integer pageSize, Long courseId, Long authorId, String type, Long questionBankId) {
        String backUrl = buildQuestionsBackUrl(page, pageSize, courseId, authorId, type, questionBankId);
        if (!backUrl.contains("?")) {
            return baseUrl;
        }
        return baseUrl + "?" + backUrl.substring(backUrl.indexOf('?') + 1);
    }

    private String appendQuestionContext(String baseUrl, QuestionNavigationContext navigationContext) {
        String normalizedBackUrl = normalizeInternalBackUrl(navigationContext.backUrl());
        if (normalizedBackUrl != null) {
            return UriComponentsBuilder.fromPath(baseUrl)
                    .queryParam(ControllerSettings.ATTR_BACK_URL, normalizedBackUrl)
                    .build()
                    .encode()
                    .toUriString();
        }
        return appendQuestionListContext(baseUrl, navigationContext.page(), navigationContext.pageSize(), navigationContext.courseId(),
                navigationContext.authorId(), navigationContext.type(), navigationContext.questionBankId());
    }

    private String resolveBackToQuestionsUrl(QuestionNavigationContext navigationContext) {
        String normalizedBackUrl = normalizeInternalBackUrl(navigationContext.backUrl());
        return normalizedBackUrl != null ? normalizedBackUrl : buildQuestionsBackUrl(
                navigationContext.page(),
                navigationContext.pageSize(),
                navigationContext.courseId(),
                navigationContext.authorId(),
                navigationContext.type(),
                navigationContext.questionBankId());
    }

    private String normalizeInternalBackUrl(String backUrl) {
        if (backUrl == null || backUrl.isBlank()) {
            return null;
        }

        String trimmedBackUrl = backUrl.trim();
        if (trimmedBackUrl.startsWith("http://") || trimmedBackUrl.startsWith("https://") || trimmedBackUrl.startsWith("//")) {
            log.warn("Ignoring external backUrl: {}", trimmedBackUrl);
            return null;
        }

        return trimmedBackUrl.startsWith("/") ? trimmedBackUrl : "/" + trimmedBackUrl;
    }
}
