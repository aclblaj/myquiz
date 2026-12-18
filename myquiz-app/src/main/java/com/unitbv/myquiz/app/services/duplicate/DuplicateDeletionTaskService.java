package com.unitbv.myquiz.app.services.duplicate;

import com.unitbv.myquiz.api.dto.DuplicateDeletionJobDto;
import com.unitbv.myquiz.api.dto.DuplicateRecomputeHistoryDto;
import com.unitbv.myquiz.app.entities.Course;
import com.unitbv.myquiz.app.entities.DuplicateDeletionJob;
import com.unitbv.myquiz.app.exception.ApiException;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.repositories.CourseRepository;
import com.unitbv.myquiz.app.repositories.DuplicateDeletionJobRepository;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.context.annotation.Lazy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

@Service
public class DuplicateDeletionTaskService {
    private static final Logger log = LoggerFactory.getLogger(DuplicateDeletionTaskService.class);
    private static final List<String> ACTIVE = List.of("QUEUED", "RUNNING");
    private final CourseRepository courseRepository;
    private final CourseDuplicateManagementService duplicateManagementService;
    private final DuplicateRecomputeHistoryService historyService;
    private final DuplicateDeletionJobRepository jobRepository;
    private final JdbcTemplate jdbcTemplate;
    private final Executor executor;
    private final DuplicateDeletionTaskService self;

    public DuplicateDeletionTaskService(CourseRepository courseRepository,
            CourseDuplicateManagementService duplicateManagementService,
            DuplicateRecomputeHistoryService historyService, DuplicateDeletionJobRepository jobRepository,
            JdbcTemplate jdbcTemplate,
            @Qualifier("deleteExactDuplicatesTaskExecutor") Executor executor,
            @Lazy DuplicateDeletionTaskService self) {
        this.courseRepository = courseRepository;
        this.duplicateManagementService = duplicateManagementService;
        this.historyService = historyService;
        this.jobRepository = jobRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.executor = executor;
        this.self = self != null ? self : this;
    }

    @Transactional
    public DuplicateDeletionJobDto startDeleteDuplicateQuestionsInCourseAsync(Long courseId) {
        if (courseId == null) throw new InvalidRequestException("Course ID cannot be null");
        lockJobTableForMutation();
        Course course = courseRepository.findByIdForUpdate(courseId).orElseThrow(() -> new ResourceNotFoundException(
                ApiErrorCode.COURSE_NOT_FOUND, "Course not found with ID: " + courseId));
        if (jobRepository.existsByCourseIdAndStatusIn(courseId, ACTIVE))
            throw new ApiException(ApiErrorCode.CONFLICT,
                    "A duplicate deletion is already active for this course");

        DuplicateDeletionJob job = new DuplicateDeletionJob();
        job.setId(UUID.randomUUID());
        job.setCourseId(courseId);
        job.setCourseName(course.getCourse());
        job.setStatus("QUEUED");
        job.setCreatedAt(OffsetDateTime.now());
        jobRepository.saveAndFlush(job);
        UUID jobId = job.getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { DuplicateDeletionTaskService.this.enqueue(jobId); }
        });
        return toDto(job);
    }

    /** Serialize job creation with delete-all cleanup; both calls hold this lock until commit. */
    public void lockJobTableForMutation() {
        jdbcTemplate.execute("LOCK TABLE public.duplicate_deletion_job IN SHARE ROW EXCLUSIVE MODE");
    }

    private void enqueue(UUID jobId) {
        try {
            executor.execute(() -> runJob(jobId));
        } catch (RejectedExecutionException e) {
            self.finishJob(jobId, "REJECTED", "The duplicate deletion queue is full", null);
            log.warn("Duplicate deletion job {} rejected because the executor is full", jobId);
        }
    }

    private void runJob(UUID jobId) {
        DuplicateDeletionJob job = self.markRunning(jobId);
        if (job == null) return;
        OffsetDateTime startedAt = job.getStartedAt();
        long startedMs = System.currentTimeMillis();
        try {
            int before = duplicateManagementService.loadCourseQuestionCount(job.getCourseName());
            int deleted = duplicateManagementService.deleteExactDuplicatesInCourse(job.getCourseId());
            DuplicateRecomputeHistoryDto history = self.saveDeleteExactDuplicatesHistory(
                    job.getCourseId(), job.getCourseName(), before, deleted, startedAt,
                    OffsetDateTime.now(), System.currentTimeMillis() - startedMs);
            self.finishJob(jobId, "SUCCEEDED", null, history.getId());
        } catch (Exception e) {
            log.error("Duplicate deletion job {} failed", jobId, e);
            self.finishJob(jobId, "FAILED", "Duplicate deletion failed. Please retry later", null);
        }
    }

    @Transactional
    public DuplicateDeletionJob markRunning(UUID jobId) {
        DuplicateDeletionJob job = jobRepository.findById(jobId).orElse(null);
        if (job == null || !"QUEUED".equals(job.getStatus())) return null;
        job.setStatus("RUNNING");
        job.setStartedAt(OffsetDateTime.now());
        return jobRepository.save(job);
    }

    @Transactional
    public void finishJob(UUID jobId, String status, String error, Long historyId) {
        jobRepository.findById(jobId).ifPresent(job -> {
            job.setStatus(status);
            job.setError(error);
            job.setHistoryId(historyId);
            job.setFinishedAt(OffsetDateTime.now());
            jobRepository.save(job);
        });
    }

    @Transactional(readOnly = true)
    public DuplicateDeletionJobDto getJob(UUID jobId) {
        return jobRepository.findById(jobId).map(this::toDto)
                .orElseThrow(() -> new ResourceNotFoundException(ApiErrorCode.RESOURCE_NOT_FOUND, "Duplicate deletion job not found"));
    }

    @Transactional(readOnly = true)
    public DuplicateDeletionJobDto getLatestJob(Long courseId) {
        return jobRepository.findFirstByCourseIdOrderByCreatedAtDesc(courseId).map(this::toDto)
                .orElseThrow(() -> new ResourceNotFoundException(ApiErrorCode.RESOURCE_NOT_FOUND, "No duplicate deletion job found for course"));
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterruptedJobs() {
        self.interruptUnfinishedJobs();
    }

    @Transactional
    public void interruptUnfinishedJobs() {
        for (DuplicateDeletionJob job : jobRepository.findByStatusIn(ACTIVE)) {
            job.setStatus("INTERRUPTED");
            job.setError("Application restarted before the job completed; review data before retrying");
            job.setFinishedAt(OffsetDateTime.now());
            jobRepository.save(job);
        }
    }

    @Transactional
    public DuplicateRecomputeHistoryDto saveDeleteExactDuplicatesHistory(Long courseId, String courseName,
            int totalQuestions, int deletedCount, OffsetDateTime startedAt, OffsetDateTime endedAt, long durationMs) {
        return historyService.saveExactDuplicateDeletionHistory(
                courseId, courseName, totalQuestions, deletedCount, startedAt, endedAt, durationMs);
    }

    private DuplicateDeletionJobDto toDto(DuplicateDeletionJob job) {
        DuplicateDeletionJobDto dto = new DuplicateDeletionJobDto();
        dto.setJobId(job.getId()); dto.setCourseId(job.getCourseId()); dto.setCourseName(job.getCourseName());
        dto.setStatus(job.getStatus()); dto.setError(job.getError()); dto.setCreatedAt(job.getCreatedAt());
        dto.setStartedAt(job.getStartedAt()); dto.setFinishedAt(job.getFinishedAt()); dto.setHistoryId(job.getHistoryId());
        return dto;
    }

}
