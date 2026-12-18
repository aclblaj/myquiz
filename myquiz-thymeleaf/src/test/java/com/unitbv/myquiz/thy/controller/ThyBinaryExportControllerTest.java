package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.service.BusinessApiClient;
import com.unitbv.myquiz.thy.service.SessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.ObjectMapper;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ThyBinaryExportControllerTest {
    private static final byte[] PAYLOAD = new byte[]{0x00, 0x21, (byte) 0xFF, 0x0A};

    private final SessionService sessionService = mock(SessionService.class);
    private final RestTemplate restTemplate = mock(RestTemplate.class);
    private final ApiErrorTranslator errorTranslator = new ApiErrorTranslator(new ObjectMapper());
    private MockMvc questionBankMvc;
    private MockMvc courseMvc;

    @BeforeEach
    void setUp() {
        when(sessionService.validateSessionOrRedirect()).thenReturn(null);
        when(sessionService.getAuthorizationHeader()).thenReturn(new HttpEntity<>(new HttpHeaders()));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(byte[].class)))
                .thenReturn(ResponseEntity.ok()
                        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=api-export.bin")
                        .body(PAYLOAD));

        ThyQuestionBankController questionBankController = new ThyQuestionBankController(
                new BusinessApiClient(restTemplate), sessionService, errorTranslator);
        ReflectionTestUtils.setField(questionBankController, "apiBaseUrl", "http://localhost:8082/api");
        questionBankMvc = MockMvcBuilders.standaloneSetup(questionBankController).build();

        ThyCourseController courseController = new ThyCourseController(
                new BusinessApiClient(restTemplate), sessionService, errorTranslator);
        ReflectionTestUtils.setField(courseController, "apiBaseUrl", "http://localhost:8082/api");
        courseMvc = MockMvcBuilders.standaloneSetup(courseController).build();
    }

    @Test
    void questionBankCsvAndXmlExportsForwardExactBinaryPayload() throws Exception {
        questionBankMvc.perform(get("/question-banks/22/export-mc"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=questionBank_22_mc.csv"))
                .andExpect(content().bytes(PAYLOAD));

        questionBankMvc.perform(get("/question-banks/22/export-tf"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=questionBank_22_tf.csv"))
                .andExpect(content().bytes(PAYLOAD));

        questionBankMvc.perform(get("/question-banks/22/export-xml"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=api-export.bin"))
                .andExpect(content().bytes(PAYLOAD));
    }

    @Test
    void courseXmlExportForwardsExactBinaryPayloadAndApiFilename() throws Exception {
        courseMvc.perform(get("/courses/14/export-xml"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=api-export.bin"))
                .andExpect(content().bytes(PAYLOAD));
    }
}
