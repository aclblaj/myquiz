package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.dto.QuestionBankDto;
import com.unitbv.myquiz.api.dto.QuestionDto;
import com.unitbv.myquiz.api.dto.QuestionDuplicateDto;
import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.api.types.QuestionType;
import com.unitbv.myquiz.thy.service.BusinessApiClient;
import com.unitbv.myquiz.thy.service.QuestionCorrectionService;
import com.unitbv.myquiz.thy.service.SessionService;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.client.HttpClientErrorException;
import tools.jackson.databind.ObjectMapper;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@ExtendWith(MockitoExtension.class)
class ThyQuestionControllerBlankAuthorIdTest {

    @Mock
    private SessionService sessionService;

    @Mock
    private RestTemplate restTemplate;

    @Mock
    private QuestionCorrectionService questionCorrectionService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ThyQuestionController controller = new ThyQuestionController(sessionService, new BusinessApiClient(restTemplate),
                questionCorrectionService, new ApiErrorTranslator(new ObjectMapper()));
        ReflectionTestUtils.setField(controller, "apiBaseUrl", "http://localhost:8888/api");
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void getQuestionById_acceptsBlankAuthorIdAndTypeQueryParameters() throws Exception {
        QuestionDto question = new QuestionDto();
        question.setId(5806L);
        question.setType(QuestionType.MULTICHOICE);
        question.setTitle("Sample question");

        QuestionBankDto bank = new QuestionBankDto();
        bank.setId(30L);
        bank.setName("QB 30");
        bank.setCourse("BD");

        when(sessionService.validateSessionOrRedirect()).thenReturn(null);
        when(sessionService.getAuthorizationHeader()).thenReturn(new HttpEntity<Void>(new HttpHeaders()));
        when(sessionService.getLoggedInUser()).thenReturn(null);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(QuestionDto.class)))
                .thenReturn(ResponseEntity.ok(question));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(QuestionBankDto[].class)))
                .thenReturn(ResponseEntity.ok(new QuestionBankDto[]{bank}));

        mockMvc.perform(get("/questions/5806")
                        .queryParam("course", "BD")
                        .queryParam("questionBankId", "30")
                        .queryParam("authorId", "")
                        .queryParam("type", "")
                        .queryParam("page", "1")
                        .queryParam("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(view().name(ControllerSettings.VIEW_QUESTION_VIEW));
    }

    @Test
    void showQuestionDuplicates_acceptsBlankOptionalNumericQueryParameters() throws Exception {
        QuestionDuplicateDto duplicate = new QuestionDuplicateDto();
        duplicate.setQuestionId(5807L);
        duplicate.setTitle("Duplicate question");

        QuestionDto question = new QuestionDto();
        question.setId(12594L);
        question.setType(QuestionType.MULTICHOICE);
        question.setTitle("Source question");
        question.setDuplicates(java.util.List.of(duplicate));

        when(sessionService.validateSessionOrRedirect()).thenReturn(null);
        when(sessionService.getAuthorizationHeader()).thenReturn(new HttpEntity<Void>(new HttpHeaders()));
        when(sessionService.getLoggedInUser()).thenReturn(null);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(QuestionDto.class)))
                .thenReturn(ResponseEntity.ok(question));

        mockMvc.perform(get("/questions/12594/duplicates")
                        .queryParam("courseId", "")
                        .queryParam("questionBankId", "34")
                        .queryParam("authorId", "")
                        .queryParam("type", "")
                        .queryParam("page", "1")
                        .queryParam("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(view().name(ControllerSettings.VIEW_QUESTION_DUPLICATES))
                .andExpect(model().attribute(ControllerSettings.ATTR_DUPLICATES, hasSize(1)))
                .andExpect(model().attribute(ControllerSettings.ATTR_SELECTED_QUESTION_BANK_ID, 34L));
    }

    @Test
    void showQuestionDuplicates_forbiddenKeepsSessionAndShowsSafePermissionMessage() throws Exception {
        when(sessionService.validateSessionOrRedirect()).thenReturn(null);
        when(sessionService.getAuthorizationHeader()).thenReturn(new HttpEntity<Void>(new HttpHeaders()));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(QuestionDto.class)))
                .thenThrow(remoteError(HttpStatus.FORBIDDEN, "{\"code\":\"ACCESS_DENIED\"}"));

        mockMvc.perform(get("/questions/12594/duplicates"))
                .andExpect(status().isOk())
                .andExpect(view().name(ControllerSettings.VIEW_QUESTION_LIST))
                .andExpect(model().attribute(ControllerSettings.ATTR_ERROR_MESSAGE,
                        "You do not have permission to perform this operation."));

        verify(sessionService, never()).invalidateCurrentSession();
    }

    @Test
    void showQuestionDuplicates_unauthorizedInvalidatesSessionAndReturnsLoginRedirect() throws Exception {
        when(sessionService.validateSessionOrRedirect()).thenReturn(null);
        when(sessionService.getAuthorizationHeader()).thenReturn(new HttpEntity<Void>(new HttpHeaders()));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(QuestionDto.class)))
                .thenThrow(remoteError(HttpStatus.UNAUTHORIZED, "{\"code\":\"AUTHENTICATION_REQUIRED\"}"));

        mockMvc.perform(get("/questions/12594/duplicates"))
                .andExpect(status().is3xxRedirection())
                .andExpect(view().name(ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN));

        verify(sessionService).invalidateCurrentSession();
    }

    @Test
    void showQuestionDuplicatesWithoutLinksRendersAnEmptyList() throws Exception {
        QuestionDto question = new QuestionDto();
        question.setId(12594L);
        question.setType(QuestionType.MULTICHOICE);
        question.setDuplicates(java.util.List.of());
        when(sessionService.validateSessionOrRedirect()).thenReturn(null);
        when(sessionService.getAuthorizationHeader()).thenReturn(new HttpEntity<Void>(new HttpHeaders()));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(QuestionDto.class)))
                .thenReturn(ResponseEntity.ok(question));

        mockMvc.perform(get("/questions/12594/duplicates"))
                .andExpect(status().isOk())
                .andExpect(view().name(ControllerSettings.VIEW_QUESTION_DUPLICATES))
                .andExpect(model().attribute(ControllerSettings.ATTR_DUPLICATES, hasSize(0)));
    }

    @Test
    void removeAllDuplicatesKeepsNavigationFiltersAndShowsSuccess() throws Exception {
        when(sessionService.validateSessionOrRedirect()).thenReturn(null);
        when(sessionService.createAuthorizedRequest()).thenReturn(new HttpEntity<>(new HttpHeaders()));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(Void.class)))
                .thenReturn(ResponseEntity.noContent().build());

        mockMvc.perform(post("/questions/12594/duplicates/remove-all")
                        .queryParam("courseId", "7")
                        .queryParam("questionBankId", "34")
                        .queryParam("authorId", "8")
                        .queryParam("type", "MULTICHOICE")
                        .queryParam("page", "2")
                        .queryParam("pageSize", "20"))
                .andExpect(status().is3xxRedirection())
                .andExpect(view().name(org.hamcrest.Matchers.startsWith("redirect:/questions/12594/duplicates")))
                .andExpect(view().name(containsString("courseId=7")))
                .andExpect(view().name(containsString("questionBankId=34")))
                .andExpect(view().name(containsString("page=2&pageSize=20")))
                .andExpect(flash().attribute(ControllerSettings.ATTR_SUCCESS_MESSAGE,
                        ControllerSettings.MSG_ALL_DUPLICATES_REMOVED_SUCCESS));
    }

    @Test
    void removeSelectedDuplicatesNotFoundShowsSpecificMessageAndKeepsPage() throws Exception {
        when(sessionService.validateSessionOrRedirect()).thenReturn(null);
        when(sessionService.createAuthorizedRequest(any())).thenReturn(new HttpEntity<>(new HttpHeaders()));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(Void.class)))
                .thenThrow(remoteError(HttpStatus.NOT_FOUND, "{\"code\":\"QUESTION_NOT_FOUND\"}"));

        mockMvc.perform(post("/questions/12594/duplicates/remove")
                        .queryParam("duplicateQuestionIds", "12595")
                        .queryParam("courseId", "7")
                        .queryParam("page", "2")
                        .queryParam("pageSize", "20"))
                .andExpect(status().is3xxRedirection())
                .andExpect(view().name(containsString("redirect:/questions/12594/duplicates")))
                .andExpect(view().name(containsString("courseId=7")))
                .andExpect(view().name(containsString("page=2&pageSize=20")))
                .andExpect(flash().attribute(ControllerSettings.ATTR_ERROR_MESSAGE,
                        ControllerSettings.MSG_QUESTION_NOT_FOUND));
    }

    private HttpClientErrorException remoteError(HttpStatus status, String payload) {
        return HttpClientErrorException.create(status, status.getReasonPhrase(), HttpHeaders.EMPTY,
                payload.getBytes(java.nio.charset.StandardCharsets.UTF_8), java.nio.charset.StandardCharsets.UTF_8);
    }
}


