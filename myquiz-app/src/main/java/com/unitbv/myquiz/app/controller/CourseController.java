package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.api.dto.CourseDto;
import com.unitbv.myquiz.api.dto.CourseDuplicateRecomputeResultDto;
import com.unitbv.myquiz.api.dto.CourseUpsertDto;
import com.unitbv.myquiz.api.dto.DuplicateRecomputeHistoryDto;
import com.unitbv.myquiz.api.dto.DuplicateDeletionJobDto;
import com.unitbv.myquiz.api.dto.DuplicateStatisticsDto;
import com.unitbv.myquiz.api.interfaces.CourseApi;
import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.app.exception.ApiException;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.services.course.CourseService;
import com.unitbv.myquiz.app.services.duplicate.DuplicateDeletionTaskService;
import com.unitbv.myquiz.app.services.files.ExportService;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * REST Controller for Course management operations.
 * Provides endpoints for CRUD operations on courses.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/courses")
public class CourseController implements CourseApi {
    private static final Logger log = LoggerFactory.getLogger(CourseController.class);
    private final CourseService courseService;
    private final ExportService exportService;
    private final DuplicateDeletionTaskService duplicateDeletionTaskService;

    @Override
    public ResponseEntity<List<CourseDto>> getAllCourses() {
        log.info("Getting all courses");
        List<CourseDto> courses = courseService.getAllCourses();
        return ResponseEntity.ok(courses);
    }

    @Override
    public ResponseEntity<Void> deleteCourseById(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        log.info("Deleting course with id: {}", id);
        courseService.deleteCourseById(id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<CourseDto> findById(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        log.info("Finding course with id: {}", id);
        return ResponseEntity.ok(courseService.findById(id));
    }

    @Override
    public ResponseEntity<Void> updateCourse(
            @PathVariable(ControllerSettings.PATH_ID) Long id,
            @Valid @RequestBody CourseUpsertDto courseDto) {
        log.info("Updating course with id: {}", id);
        courseService.updateCourseFromInput(id, courseDto);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<CourseDto> createCourse(@Valid @RequestBody CourseUpsertDto courseDto) {
        log.info("Creating new course: {}", courseDto);
        return ResponseEntity.status(HttpStatus.CREATED).body(courseService.createCourseFromInput(courseDto));
    }

    @Override
    public ResponseEntity<byte[]> exportCourseXml(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        if (!hasExportXmlPermission()) {
            throw new ApiException(ApiErrorCode.ACCESS_DENIED, "EXPORT_XML permission required");
        }

        CourseDto course = courseService.findById(id);

        String courseName = course.getCourse();
        String xml = exportService.generateCourseXml(courseName);
        String safeCourseName = courseName != null ? courseName.replaceAll("[^a-zA-Z0-9]", "_") : "course";
        String filename = safeCourseName + "_all_questionBanks.xml";

        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_XML)
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
            .body(xml.getBytes(StandardCharsets.UTF_8));
    }

    private boolean hasExportXmlPermission() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return false;
        }
        return auth.getAuthorities().stream()
            .anyMatch(authority -> ControllerSettings.PERMISSION_EXPORT_XML.equals(authority.getAuthority()));
    }

    @Override
    public ResponseEntity<CourseDuplicateRecomputeResultDto> recomputeCourseDuplicates(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        CourseDuplicateRecomputeResultDto result = courseService.recomputeDuplicatesForCourse(id);
        return ResponseEntity.ok(result);
    }

    @Override
    public ResponseEntity<CourseDuplicateRecomputeResultDto> recomputeCourseDuplicatesWithStrategy(
            @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) Long courseId,
            @RequestParam(ControllerSettings.PARAM_STRATEGY) String strategy,
            @RequestParam(value = ControllerSettings.ATTR_QUESTION_BANK_ID, required = false) Long questionBankId,
            @RequestParam(value = ControllerSettings.ATTR_AUTHOR_ID, required = false) Long authorId) {
        validateScope(courseId, questionBankId, authorId);
        validateStrategy(strategy);

        CourseDuplicateRecomputeResultDto result;
        if (questionBankId != null && authorId != null) {
            result = courseService.recomputeDuplicatesForAuthor(questionBankId, authorId, strategy);
        } else if (questionBankId != null) {
            result = courseService.recomputeDuplicatesForQuestionBank(questionBankId, strategy);
        } else {
            result = courseService.recomputeDuplicatesForCourseWithStrategy(courseId, strategy);
        }
        return ResponseEntity.ok(result);
    }

    @Override
    public ResponseEntity<DuplicateStatisticsDto> getDuplicateStatistics(
            @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) Long courseId,
            @RequestParam(value = ControllerSettings.ATTR_QUESTION_BANK_ID, required = false) Long questionBankId,
            @RequestParam(value = ControllerSettings.ATTR_AUTHOR_ID, required = false) Long authorId) {
        validateScope(courseId, questionBankId, authorId);

        DuplicateStatisticsDto statistics;
        if (questionBankId != null && authorId != null) {
            statistics = courseService.getDuplicateStatisticsForAuthor(questionBankId, authorId);
        } else if (questionBankId != null) {
            statistics = courseService.getDuplicateStatisticsForQuestionBank(questionBankId);
        } else {
            statistics = courseService.getDuplicateStatistics(courseId);
        }
        return ResponseEntity.ok(statistics);
    }

    @Override
    public ResponseEntity<Integer> clearDuplicatesForCourse(
            @RequestParam(value = ControllerSettings.ATTR_COURSE_ID, required = false) Long courseId,
            @RequestParam(value = ControllerSettings.ATTR_QUESTION_BANK_ID, required = false) Long questionBankId,
            @RequestParam(value = ControllerSettings.ATTR_AUTHOR_ID, required = false) Long authorId) {
        validateScope(courseId, questionBankId, authorId);

        int clearedCount;
        if (questionBankId != null && authorId != null) {
            clearedCount = courseService.clearDuplicatesForAuthor(questionBankId, authorId);
        } else if (questionBankId != null) {
            clearedCount = courseService.clearDuplicatesForQuestionBank(questionBankId);
        } else {
            clearedCount = courseService.clearDuplicatesForCourse(courseId);
        }
        return ResponseEntity.ok(clearedCount);
    }

    // ---- Recompute History endpoints ----

    @Override
    public ResponseEntity<List<DuplicateRecomputeHistoryDto>> getRecomputeHistory() {
        List<DuplicateRecomputeHistoryDto> history = courseService.getRecomputeHistory();
        return ResponseEntity.ok(history);
    }

    @Override
    public ResponseEntity<DuplicateRecomputeHistoryDto> saveRecomputeHistory(
            @Valid @RequestBody DuplicateRecomputeHistoryDto historyDto) {
        CourseDuplicateRecomputeResultDto result = buildResultFromHistoryDto(historyDto);
        DuplicateRecomputeHistoryDto saved = courseService.saveRecomputeHistory(
                result,
                historyDto.getStrategy(),
                historyDto.getCourseId(),
                historyDto.getQuestionBankId(),
                historyDto.getAuthorId());
        return ResponseEntity.ok(saved);
    }

    @Override
    public ResponseEntity<Void> deleteRecomputeHistoryEntry(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        courseService.deleteRecomputeHistoryEntry(id);
        return ResponseEntity.noContent().build();
    }

    private CourseDuplicateRecomputeResultDto buildResultFromHistoryDto(DuplicateRecomputeHistoryDto dto) {
        if (dto == null) {
            throw new InvalidRequestException("History payload cannot be null");
        }
        CourseDuplicateRecomputeResultDto result = new CourseDuplicateRecomputeResultDto();
        result.setCourseId(dto.getCourseId());
        result.setCourseName(dto.getCourseName());
        result.setTotalQuestions(dto.getTotalQuestions());
        result.setMultichoiceQuestions(dto.getMultichoiceQuestions());
        result.setTruefalseQuestions(dto.getTruefalseQuestions());
        result.setDuplicateLinksRemoved(dto.getDuplicateLinksRemoved());
        result.setDuplicateErrorsRemoved(dto.getDuplicateErrorsRemoved());
        result.setDuplicateErrorsCreated(dto.getDuplicateErrorsCreated());
        result.setStartedAt(dto.getStartedAt());
        result.setEndedAt(dto.getEndedAt());
        result.setDurationMs(dto.getDurationMs());
        return result;
    }

    @Override
    public ResponseEntity<Integer> createDefaultCourses() {
        int createdCount = courseService.createDefaultCourses();
        log.info("Created {} default courses", createdCount);
        return ResponseEntity.ok(createdCount);
    }

    @Override
    public ResponseEntity<DuplicateDeletionJobDto> deleteDuplicateQuestionsInCourse(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        log.info("Starting background deletion of duplicate questions for course id: {}", id);
        DuplicateDeletionJobDto job = duplicateDeletionTaskService.startDeleteDuplicateQuestionsInCourseAsync(id);
        // The after-commit callback may already have changed QUEUED to RUNNING or REJECTED.
        job = duplicateDeletionTaskService.getJob(job.getJobId());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
            .body(job);
    }

    @Override
    public ResponseEntity<DuplicateDeletionJobDto> getDeleteDuplicateQuestionsStatus(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        return ResponseEntity.ok(duplicateDeletionTaskService.getLatestJob(id));
    }

    @Override
    public ResponseEntity<DuplicateDeletionJobDto> getDeleteDuplicateQuestionsJob(@PathVariable(ControllerSettings.PATH_JOB_ID) java.util.UUID jobId) {
        return ResponseEntity.ok(duplicateDeletionTaskService.getJob(jobId));
    }

    private void validateScope(Long courseId, Long questionBankId, Long authorId) {
        if (authorId != null && questionBankId == null) {
            throw new InvalidRequestException("Author scope requires a questionBankId");
        }
        if (courseId == null && questionBankId == null) {
            throw new InvalidRequestException("At least one scope identifier is required");
        }
    }

    private void validateStrategy(String strategy) {
        if (strategy == null || strategy.isBlank()) {
            throw new InvalidRequestException("Strategy cannot be null or blank");
        }
    }
}
