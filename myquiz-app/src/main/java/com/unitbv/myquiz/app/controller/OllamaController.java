package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.api.settings.ControllerSettings;

import com.unitbv.myquiz.api.dto.OllamaRequestDto;
import com.unitbv.myquiz.api.dto.OllamaResponseDto;
import com.unitbv.myquiz.api.dto.QuestionImprovementAcknowledgementDto;
import com.unitbv.myquiz.api.interfaces.OllamaApi;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.services.integration.OllamaService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * REST controller for Ollama AI integration endpoints
 */
@RestController
@RequestMapping("/api/ollama")
public class OllamaController implements OllamaApi {

    private static final Logger log = LoggerFactory.getLogger(OllamaController.class);
    private final OllamaService ollamaService;

    // Remove @Autowired for constructor injection (Spring 4.3+ does this automatically)
    public OllamaController(OllamaService ollamaService) {
        this.ollamaService = ollamaService;
    }

    /**
     * Generate AI response using Ollama
     */
    @Override
    public ResponseEntity<OllamaResponseDto> generateContent(@Valid @RequestBody OllamaRequestDto request) {
        return ResponseEntity.ok(ollamaService.generateResponse(request.getModel(), request.getPrompt()));
    }

    @Override
    public ResponseEntity<OllamaResponseDto> generateQuestions(
        @RequestParam(ControllerSettings.PARAM_TOPIC) String topic,
            @RequestParam(value = ControllerSettings.PARAM_COUNT, defaultValue = "5") Integer count) {
        if (topic == null || topic.isBlank() || count == null || count < 1) {
            throw new InvalidRequestException("Topic and count must be valid");
        }

        String prompt = "Generate " + count + " quiz questions about the following topic: " + topic.trim();
        return ResponseEntity.ok(ollamaService.generateResponse(null, prompt));
    }

    /**
     * Improve questions using AI
     */
    @Override
    public ResponseEntity<QuestionImprovementAcknowledgementDto> improveQuestions(@NotEmpty @RequestBody List<Long> questionIds) {
        QuestionImprovementAcknowledgementDto response = new QuestionImprovementAcknowledgementDto(
                "Question improvement request acknowledged; processing is not implemented",
                questionIds,
                OffsetDateTime.now());
        return ResponseEntity.ok(response);
    }

    /**
     * Get AI model status and availability
     */
    @Override
    public ResponseEntity<String> checkStatus() {
        try {
            if (ollamaService.testConnection()) {
                return ResponseEntity.ok("operational");
            }
            return ResponseEntity.status(503).body("unavailable");
        } catch (Exception e) {
            log.atError().setCause(e).log("Error checking AI service status");
            return ResponseEntity.status(503).body("unavailable");
        }
    }
}
