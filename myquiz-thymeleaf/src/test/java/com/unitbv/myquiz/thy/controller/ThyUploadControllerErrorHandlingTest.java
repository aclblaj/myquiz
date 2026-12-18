package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.api.dto.ArchiveFolderUploadResultDto;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.service.BusinessApiClient;
import com.unitbv.myquiz.thy.service.SessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.View;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@ExtendWith(MockitoExtension.class)
class ThyUploadControllerErrorHandlingTest {

    @Mock
    private SessionService sessionService;

    @Mock
    private RestTemplate restTemplate;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        when(sessionService.validateSessionOrRedirect()).thenReturn(null);
        when(sessionService.createMultipartRequest(any())).thenReturn(new HttpEntity<>(new HttpHeaders()));

        ThyUploadController controller = new ThyUploadController(
                sessionService, new BusinessApiClient(restTemplate),
                new ApiErrorTranslator(new tools.jackson.databind.ObjectMapper()));
        ReflectionTestUtils.setField(controller, "apiBaseUrl", "http://localhost:8080/api");
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setViewResolvers((viewName, locale) -> noOpView())
                .build();
    }

    private View noOpView() {
        return (model, request, response) -> {
            // The test asserts the selected view and model; template rendering is out of scope here.
        };
    }

    @Test
    void excelUploadMapsNetworkFailureToSafeMessage() throws Exception {
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenThrow(new ResourceAccessException("storage password=secret"));

        MockMultipartFile file = new MockMultipartFile(
                "file", "questions.xlsx", "application/vnd.ms-excel",
                "xlsx".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/uploads/excel-file")
                        .file(file)
                        .param("username", "alice")
                        .param("courseId", "12")
                        .param("name", "questions")
                        .param("template", "DEFAULT"))
                .andExpect(view().name(ControllerSettings.VIEW_SUCCESS))
                .andExpect(model().attribute(ControllerSettings.ATTR_MESSAGE,
                        "A required service is temporarily unavailable. Please try again later."));
    }

    @Test
    void excelUploadForwardsTheFieldsRequiredByTheApi() throws Exception {
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok("Excel uploaded"));
        MockMultipartFile file = new MockMultipartFile(
                "file", "questions.xlsx", "application/vnd.ms-excel", "xlsx".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/uploads/excel-file").file(file)
                        .param("username", "alice").param("courseId", "12")
                        .param("name", "questions").param("template", "DEFAULT"))
                .andExpect(view().name(ControllerSettings.VIEW_SUCCESS));

        org.mockito.ArgumentCaptor<MultiValueMap> bodyCaptor = forClass(MultiValueMap.class);
        verify(sessionService).createMultipartRequest(bodyCaptor.capture());
        MultiValueMap<?, ?> body = bodyCaptor.getValue();
        assertEquals("alice", ((List<?>) body.get(ControllerSettings.FIELD_USERNAME)).get(0));
        assertEquals(12L, ((List<?>) body.get(ControllerSettings.ATTR_COURSE_ID)).get(0));
        assertEquals("questions", ((List<?>) body.get(ControllerSettings.FIELD_NAME)).get(0));
        assertEquals("DEFAULT", ((List<?>) body.get(ControllerSettings.FIELD_TEMPLATE)).get(0));
        assertEquals(1, ((List<?>) body.get(ControllerSettings.FIELD_FILE)).size());
    }

    @Test
    void archiveUploadForwardsQuestionBankUnderApiFieldName() throws Exception {
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok("Archive uploaded"));

        MockMultipartFile archive = new MockMultipartFile(
                "archive", "questions.zip", "application/zip", "zip-content".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/uploads/archive-file")
                        .file(archive)
                        .param("courseId", "12")
                        .param(ControllerSettings.FIELD_QUESTION_BANK, "Basics")
                        .param(ControllerSettings.ATTR_STUDY_YEAR, "Y2025_2026"))
                .andExpect(view().name(ControllerSettings.VIEW_SUCCESS));

        org.mockito.ArgumentCaptor<MultiValueMap> bodyCaptor = forClass(MultiValueMap.class);
        verify(sessionService).createMultipartRequest(bodyCaptor.capture());
        MultiValueMap<?, ?> body = bodyCaptor.getValue();
        assertEquals("Basics", ((List<?>) body.get(ControllerSettings.FIELD_QUESTION_BANK)).get(0));
        assertFalse(body.containsKey(ControllerSettings.ATTR_QUESTION_BANK_NAME));
    }

    @Test
    void archiveFolderUploadForwardsAllArchivesAndStudyYear() throws Exception {
        when(restTemplate.exchange(anyString(), eq(org.springframework.http.HttpMethod.POST), any(),
                eq(ArchiveFolderUploadResultDto.class)))
                .thenReturn(ResponseEntity.ok(new ArchiveFolderUploadResultDto()));
        MockMultipartFile first = new MockMultipartFile("archives", "first.zip", "application/zip", new byte[]{1});
        MockMultipartFile second = new MockMultipartFile("archives", "second.zip", "application/zip", new byte[]{2});

        mockMvc.perform(multipart("/uploads/archive-folder").file(first).file(second)
                        .param(ControllerSettings.ATTR_STUDY_YEAR, "Y2025_2026"))
                .andExpect(view().name(ControllerSettings.VIEW_UPLOAD_ARCHIVE_FOLDER));

        org.mockito.ArgumentCaptor<MultiValueMap> bodyCaptor = forClass(MultiValueMap.class);
        verify(sessionService).createMultipartRequest(bodyCaptor.capture());
        MultiValueMap<?, ?> body = bodyCaptor.getValue();
        assertEquals(2, ((List<?>) body.get(ControllerSettings.FIELD_ARCHIVES)).size());
        assertEquals("Y2025_2026", ((List<?>) body.get(ControllerSettings.ATTR_STUDY_YEAR)).get(0));
    }

    @Test
    void xmlUploadMapsTheUiQuestionBankFieldToTheApiContract() throws Exception {
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok("XML imported"));
        MockMultipartFile xml = new MockMultipartFile(
                "xml", "questions.xml", "application/xml", "<quiz/>".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/uploads/xml-file").file(xml)
                        .param("courseId", "12").param("questionBank", "Basics")
                        .param(ControllerSettings.ATTR_STUDY_YEAR, "Y2025_2026"))
                .andExpect(view().name(ControllerSettings.VIEW_SUCCESS));

        org.mockito.ArgumentCaptor<MultiValueMap> bodyCaptor = forClass(MultiValueMap.class);
        verify(sessionService).createMultipartRequest(bodyCaptor.capture());
        MultiValueMap<?, ?> body = bodyCaptor.getValue();
        assertEquals("Basics", ((List<?>) body.get(ControllerSettings.ATTR_QUESTION_BANK_NAME)).get(0));
        assertFalse(body.containsKey(ControllerSettings.FIELD_QUESTION_BANK));
        assertEquals(1, ((List<?>) body.get(ControllerSettings.FIELD_XML)).size());
        assertEquals(12L, ((List<?>) body.get(ControllerSettings.ATTR_COURSE_ID)).get(0));
    }
}
