package com.unitbv.myquiz.app.services.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unitbv.myquiz.api.dto.OllamaRequestDto;
import com.unitbv.myquiz.api.dto.OllamaResponseDto;
import com.unitbv.myquiz.app.entities.Question;
import com.unitbv.myquiz.app.exception.DependencyUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Service implementation for Ollama AI integration using JSON API calls
 */
@Service
public class OllamaService {

    private static final Logger logger = LoggerFactory.getLogger(OllamaService.class);
    private static final String MSG_DEPENDENCY_UNAVAILABLE = "Ollama service is unavailable";
    private static final String MSG_REQUEST_INTERRUPTED = "Ollama request was interrupted";

    @Value("${OLLAMA_API_URL:${ollama.api.url:http://localhost:11434}}")
    private String ollamaApiUrl;

    @Value("${OLLAMA_DEFAULT_MODEL:${ollama.default.model:llama3}}")
    private String defaultModel;

    @Value("${OLLAMA_TIMEOUT_SECONDS:${ollama.timeout.seconds:60}}")
    private int timeoutSeconds;

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public OllamaService() {
        this.objectMapper = new ObjectMapper();
        this.httpClient = defaultHttpClient();
    }

    OllamaService(ObjectMapper objectMapper, HttpClient httpClient) {
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
    }

    private static HttpClient defaultHttpClient() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(60))
                .build();
    }


    public OllamaResponseDto generateResponse(String model, String prompt) {
        try {
            // Create Ollama request
            OllamaRequestDto request = OllamaRequestDto.builder()
                    .model(model != null ? model : defaultModel)
                    .prompt(prompt)
                    .stream(false)
                    .build();

            String requestJson = objectMapper.writeValueAsString(request);

            logger.info("Sending request to Ollama API with model: {} (prompt length: {} chars)",
                       request.getModel(), prompt.length());

            // Build HTTP request
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(ollamaApiUrl + "/api/generate"))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                    .build();

            // Send request and get response
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                logger.debug("Ollama API responded with data: {}",  response.body());
                OllamaResponseDto ollamaResponse = objectMapper.readValue(response.body(), OllamaResponseDto.class);
                logger.info("Received response from Ollama (length: {} chars)",
                           ollamaResponse.getResponse() != null ? ollamaResponse.getResponse().length() : 0);
                return ollamaResponse;
            } else {
                logger.error("Ollama API error: {} - {}", response.statusCode(), response.body());
                throw new DependencyUnavailableException(MSG_DEPENDENCY_UNAVAILABLE, null);
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.error("Ollama API call interrupted", e);
            throw new DependencyUnavailableException(MSG_REQUEST_INTERRUPTED, e);
        } catch (IOException e) {
            logger.error("Error calling Ollama API", e);
            throw new DependencyUnavailableException(MSG_DEPENDENCY_UNAVAILABLE, e);
        }
    }


    public String improveQuestion(Question question) {
        String prompt = String.format(
                "Îmbunătățește această întrebare pentru a fi mai clară și mai precisă:\n\n" +
                "Întrebare: %s\n" +
                "Text: %s\n\n" +
                "Răspunsuri:\n" +
                "A) %s\n" +
                "B) %s\n" +
                "C) %s\n" +
                "D) %s\n\n" +
                "Te rog să returnezi întrebarea îmbunătățită păstrând același format.",
                question.getTitle(),
                question.getText(),
                question.getResponse1(),
                question.getResponse2(),
                question.getResponse3(),
                question.getResponse4()
        );

        OllamaResponseDto response = generateResponse(defaultModel, prompt);
        return response.getResponse();
    }


    public String[] generateAlternativeAnswers(Question question, int numAlternatives) {
        String prompt = String.format(
                "Pentru următoarea întrebare, generează %d răspunsuri alternative plausibile dar incorecte:\n\n" +
                "Întrebare: %s\n" +
                "Text: %s\n\n" +
                "Răspunsul corect este unul dintre acestea:\n" +
                "- %s\n" +
                "- %s\n" +
                "- %s\n" +
                "- %s\n\n" +
                "Returnează doar răspunsurile alternative, câte unul pe linie, fără numerotare.",
                numAlternatives,
                question.getTitle(),
                question.getText(),
                question.getResponse1(),
                question.getResponse2(),
                question.getResponse3(),
                question.getResponse4()
        );

        OllamaResponseDto response = generateResponse(defaultModel, prompt);
        return response.getResponse().split("\n");
    }


    public String correctQuestionText(String questionText, String language) {
        String prompt;
        if ("ro".equals(language)) {
            prompt = String.format(
                    "Corectează gramatica și ortografia acestei întrebări în română:\n\n%s\n\n" +
                    "Returnează doar textul corectat, fără explicații suplimentare.",
                    questionText
            );
        } else {
            prompt = String.format(
                    "Correct the grammar and spelling of this question in English:\n\n%s\n\n" +
                    "Return only the corrected text without additional explanations.",
                    questionText
            );
        }

        OllamaResponseDto response = generateResponse(defaultModel, prompt);
        return response.getResponse().trim();
    }


    public String generateExplanation(Question question) {
        String prompt = String.format(
                "Pentru următoarea întrebare, generează o explicație detaliată pentru răspunsul corect:\n\n" +
                "Întrebare: %s\n" +
                "Text: %s\n\n" +
                "Răspunsuri:\n" +
                "A) %s (punctaj: %.1f)\n" +
                "B) %s (punctaj: %.1f)\n" +
                "C) %s (punctaj: %.1f)\n" +
                "D) %s (punctaj: %.1f)\n\n" +
                "Explică de ce răspunsul cu punctajul cel mai mare este corect și de ce celelalte sunt incorecte.",
                question.getTitle(),
                question.getText(),
                question.getResponse1(), question.getWeightResponse1(),
                question.getResponse2(), question.getWeightResponse2(),
                question.getResponse3(), question.getWeightResponse3(),
                question.getResponse4(), question.getWeightResponse4()
        );

        OllamaResponseDto response = generateResponse(defaultModel, prompt);
        return response.getResponse();
    }

    /**
     * Test connection to Ollama API
     * @return true if connection is successful
     */
    public boolean testConnection() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(ollamaApiUrl + "/api/tags"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200;
        } catch (Exception e) {
            logger.warn("Cannot connect to Ollama API at {}: {}", ollamaApiUrl, e.getMessage());
            return false;
        }
    }
}
