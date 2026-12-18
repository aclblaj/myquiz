package com.unitbv.myquiz.app.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.http.ProblemDetail;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProblemDetailFactoryTest {
    private ProblemDetailFactory factory;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("error.question-not-found.title", Locale.ENGLISH, "Question not found");
        messages.addMessage("error.question-not-found.detail", Locale.ENGLISH, "The requested question was not found.");
        factory = new ProblemDetailFactory(new PublicErrorCatalog(messages));

        request = new MockHttpServletRequest();
        request.setRequestURI("/api/questions/42");
        request.addPreferredLocale(Locale.ENGLISH);
    }

    @Test
    void createsStableProblemDetailWithoutTechnicalMessage() {
        ProblemDetail problem = factory.create(ApiErrorCode.QUESTION_NOT_FOUND, request, "trace-42");

        assertEquals(404, problem.getStatus());
        assertEquals("Question not found", problem.getTitle());
        assertEquals("The requested question was not found.", problem.getDetail());
        assertEquals("QUESTION_NOT_FOUND", problem.getProperties().get("code"));
        assertEquals("trace-42", problem.getProperties().get("traceId"));
        assertEquals("/api/questions/42", problem.getInstance().toString());
        assertFalse(problem.getProperties().containsKey("exception"));
        assertFalse(problem.getProperties().containsKey("cause"));
    }

    @Test
    void addsValidationViolationWithoutExposingUnexpectedDetails() {
        ProblemDetail problem = factory.create(ApiErrorCode.VALIDATION_FAILED, request, "trace-43");

        factory.addViolation(problem, "title", "must not be blank");

        assertTrue(problem.getProperties().containsKey("violations"));
    }
}
