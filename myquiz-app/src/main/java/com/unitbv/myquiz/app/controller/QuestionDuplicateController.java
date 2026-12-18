package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.api.settings.ControllerSettings;

import com.unitbv.myquiz.api.interfaces.QuestionDuplicateApi;
import com.unitbv.myquiz.app.services.duplicate.QuestionDuplicateLinkService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Standalone REST controller for individual duplicate-link operations, addressed by the
 * {@code QuestionDuplicate} link's own ID (not a question ID) - mirrors
 * {@link QuestionErrorController}'s structure.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/duplicates")
@CrossOrigin(origins = "${FRONTEND_URL}")
public class QuestionDuplicateController implements QuestionDuplicateApi {

    private static final Logger log = LoggerFactory.getLogger(QuestionDuplicateController.class);

    private final QuestionDuplicateLinkService duplicateLinkService;

    @Override
    public ResponseEntity<Void> resolveDuplicate(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        log.info("Resolving duplicate link with id: {}", id);
        duplicateLinkService.markDuplicateResolved(id);
        log.info("Duplicate link {} resolved successfully", id);
        return ResponseEntity.noContent().build();
    }
}
