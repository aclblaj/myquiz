package com.unitbv.myquiz.api.interfaces;

import com.unitbv.myquiz.api.settings.ControllerSettings;

import com.unitbv.myquiz.api.dto.OllamaRequestDto;
import com.unitbv.myquiz.api.dto.OllamaResponseDto;
import com.unitbv.myquiz.api.dto.QuestionImprovementAcknowledgementDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * API interface for Ollama AI operations.
 * This interface defines the contract for AI-powered question generation and assistance.
 */
@Tag(name = "AI Assistant", description = "AI-powered operations using Ollama")
public interface OllamaApi {

    @Operation(summary = "Generate content with Ollama", description = "Send a prompt to Ollama AI for content generation")
    @ApiResponses(value = {@ApiResponse(responseCode = "200", description = "Successfully generated content"), @ApiResponse(responseCode = "400", description = "Invalid request"), @ApiResponse(responseCode = "503", description = "AI service unavailable")})
    @PostMapping("/generate")
    ResponseEntity<OllamaResponseDto> generateContent(@Parameter(description = "Ollama request data", required = true) @Valid @RequestBody OllamaRequestDto request);

    @Operation(summary = "Generate questionBank questions", description = "Generate questionBank questions using AI based on a topic")
    @ApiResponses(value = {@ApiResponse(responseCode = "200", description = "Successfully generated questions"), @ApiResponse(responseCode = "400", description = "Invalid topic"), @ApiResponse(responseCode = "503", description = "AI service unavailable")})
    @PostMapping("/questions")
    ResponseEntity<OllamaResponseDto> generateQuestions(@Parameter(description = "Topic for question generation", required = true) @RequestParam(ControllerSettings.PARAM_TOPIC) String topic,
                                                        @Parameter(description = "Number of questions to generate") @RequestParam(value = ControllerSettings.PARAM_COUNT, defaultValue = "5") Integer count);

    @Operation(summary = "Acknowledge question-improvement request", description = "Accepts a non-empty list of question IDs and returns an acknowledgement only. AI processing is not implemented by this endpoint.")
    @ApiResponses(value = {@ApiResponse(responseCode = "200", description = "Request acknowledged; no question processing was performed"), @ApiResponse(responseCode = "400", description = "Question ID list is empty or invalid")})
    @PostMapping("/improve-questions")
    ResponseEntity<QuestionImprovementAcknowledgementDto> improveQuestions(@Parameter(description = "Question IDs included in the acknowledgement", required = true) @NotEmpty @RequestBody List<Long> questionIds);

    @Operation(summary = "Check Ollama service status", description = "Check if Ollama AI service is available")
    @ApiResponses(value = {@ApiResponse(responseCode = "200", description = "Service is available"), @ApiResponse(responseCode = "503", description = "Service unavailable")})
    @GetMapping("/status")
    ResponseEntity<String> checkStatus();
}
