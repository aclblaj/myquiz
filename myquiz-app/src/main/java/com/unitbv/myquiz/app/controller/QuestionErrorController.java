package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.api.settings.ControllerSettings;

import com.unitbv.myquiz.api.dto.QuestionErrorDto;
import com.unitbv.myquiz.api.dto.QuestionErrorFilterRequestDto;
import com.unitbv.myquiz.api.dto.QuestionErrorFilterResponseDto;
import com.unitbv.myquiz.api.interfaces.QuestionErrorApi;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import com.unitbv.myquiz.app.services.question.QuestionErrorService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST Controller for question error management.
 * Handles filtering, resolving, and deleting question validation errors.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/errors")
@CrossOrigin(origins = "${FRONTEND_URL}")
public class QuestionErrorController implements QuestionErrorApi {

    private static final Logger log = LoggerFactory.getLogger(QuestionErrorController.class);

    private final QuestionErrorService questionErrorService;

    @Override
    public ResponseEntity<QuestionErrorFilterResponseDto> filterErrors(@Valid @RequestBody QuestionErrorFilterRequestDto filterInput) {
        log.info("Filtering errors with input: {}", filterInput);
        QuestionErrorFilterResponseDto result = questionErrorService.filter(filterInput);
        return ResponseEntity.ok(result);
    }

    @Override
    public ResponseEntity<Void> deleteError(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        log.info("Deleting error with id: {}", id);
        if (!questionErrorService.deleteErrorById(id)) {
            throw new ResourceNotFoundException(ApiErrorCode.RESOURCE_NOT_FOUND, "question error id=" + id);
        }
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<QuestionErrorDto> resolveError(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        log.info("Resolving error with id: {}", id);
        QuestionErrorDto result = questionErrorService.resolveErrorById(id);
        return ResponseEntity.ok(result);
    }

    @Override
    public ResponseEntity<QuestionErrorDto> getErrorById(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        log.info("Getting error with id: {}", id);
        QuestionErrorDto result = questionErrorService.getErrorById(id);
        if (result == null) {
            throw new ResourceNotFoundException(ApiErrorCode.RESOURCE_NOT_FOUND, "question error id=" + id);
        }
        return ResponseEntity.ok(result);
    }

    @Override
    public ResponseEntity<List<QuestionErrorDto>> getAllErrors() {
        log.info("Getting all errors");
        List<QuestionErrorDto> result = questionErrorService.getAllErrors();
        return ResponseEntity.ok(result);
    }
}

