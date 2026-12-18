package com.unitbv.myquiz.app.services;

import com.unitbv.myquiz.app.services.duplicate.CourseDuplicateManagementService;
import com.unitbv.myquiz.app.services.duplicate.DuplicateDeletionTaskService;
import com.unitbv.myquiz.app.services.duplicate.DuplicateRecomputeHistoryService;

import com.unitbv.myquiz.app.entities.Course;
import com.unitbv.myquiz.app.entities.DuplicateDeletionJob;
import com.unitbv.myquiz.api.dto.DuplicateDeletionJobDto;
import com.unitbv.myquiz.app.repositories.CourseRepository;
import com.unitbv.myquiz.app.repositories.DuplicateDeletionJobRepository;
import com.unitbv.myquiz.api.dto.DuplicateRecomputeHistoryDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Optional;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DuplicateDeletionTaskServiceTest {
    @Mock CourseRepository courseRepository;
    @Mock CourseDuplicateManagementService duplicateManagementService;
    @Mock DuplicateRecomputeHistoryService historyService;
    @Mock DuplicateDeletionJobRepository jobRepository;
    @Mock JdbcTemplate jdbcTemplate;

    @Test
    void persistsJobAndFailureStateWithoutTechnicalDetails() {
        final Runnable[] task = new Runnable[1];
        Executor executor = command -> task[0] = command;
        Course course = new Course(); course.setCourse("Algorithms");
        when(courseRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(course));
        when(jobRepository.existsByCourseIdAndStatusIn(eq(42L), anyList())).thenReturn(false);
        when(jobRepository.findById(any())).thenAnswer(invocation -> Optional.ofNullable(capturedJob));
        when(jobRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(duplicateManagementService.loadCourseQuestionCount("Algorithms"))
                .thenThrow(new IllegalStateException("database password"));

        DuplicateDeletionTaskService service = service(executor);
        var accepted = startAndCommit(service);
        assertNotNull(accepted.getJobId());
        assertEquals("QUEUED", accepted.getStatus());
        verify(jdbcTemplate).execute("LOCK TABLE public.duplicate_deletion_job IN SHARE ROW EXCLUSIVE MODE");
        task[0].run();
        assertEquals("FAILED", capturedJob.getStatus());
        assertEquals("Duplicate deletion failed. Please retry later", capturedJob.getError());
        verify(jobRepository).saveAndFlush(capturedJob);
    }

    @Test
    void deletionMayCommitBeforeHistoryFailureAndOnlyAnExplicitNewJobRetries() {
        final Runnable[] task = new Runnable[1];
        Executor executor = command -> task[0] = command;
        Course course = new Course(); course.setCourse("Algorithms");
        when(courseRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(course));
        when(jobRepository.existsByCourseIdAndStatusIn(eq(42L), anyList())).thenReturn(false);
        when(jobRepository.findById(any())).thenAnswer(invocation -> Optional.ofNullable(capturedJob));
        when(jobRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(duplicateManagementService.loadCourseQuestionCount("Algorithms")).thenReturn(8);
        when(duplicateManagementService.deleteExactDuplicatesInCourse(42L)).thenReturn(3, 0);
        when(historyService.saveExactDuplicateDeletionHistory(any(), any(), anyInt(), anyInt(), any(), any(), anyLong()))
                .thenThrow(new IllegalStateException("history store unavailable"))
                .thenReturn(new DuplicateRecomputeHistoryDto());

        DuplicateDeletionTaskService service = service(executor);
        startAndCommit(service);
        task[0].run();

        assertEquals("FAILED", capturedJob.getStatus());
        assertEquals("Duplicate deletion failed. Please retry later", capturedJob.getError());
        verify(duplicateManagementService, times(1)).deleteExactDuplicatesInCourse(42L);
        verify(jobRepository, times(1)).saveAndFlush(capturedJob);

        // The failed job is terminal; retry requires a separate, explicit job-creation request.
        startAndCommit(service);
        task[0].run();
        assertEquals("SUCCEEDED", capturedJob.getStatus());
        verify(duplicateManagementService, times(2)).deleteExactDuplicatesInCourse(42L);
    }

    private DuplicateDeletionJob capturedJob;

    private DuplicateDeletionTaskService service(Executor executor) {
        when(jobRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            capturedJob = invocation.getArgument(0);
            return capturedJob;
        });
        return new DuplicateDeletionTaskService(courseRepository, duplicateManagementService, historyService,
                jobRepository, jdbcTemplate, executor, null);
    }

    @Test
    void queueRejectionIsPersistedAndReturnedByJobStatus() {
        Executor saturated = command -> { throw new java.util.concurrent.RejectedExecutionException("full"); };
        Course course = new Course(); course.setCourse("Algorithms");
        when(courseRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(course));
        when(jobRepository.existsByCourseIdAndStatusIn(eq(42L), anyList())).thenReturn(false);
        when(jobRepository.findById(any())).thenAnswer(invocation -> Optional.of(capturedJob));
        when(jobRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        DuplicateDeletionTaskService service = service(saturated);
        var accepted = startAndCommit(service);

        assertEquals("QUEUED", accepted.getStatus());
        assertEquals("The duplicate deletion queue is full", service.getJob(accepted.getJobId()).getError());
    }

    @Test
    void applicationRestartMarksActiveJobsInterruptedWithoutRetryingThem() {
        DuplicateDeletionJob queuedJob = new DuplicateDeletionJob();
        queuedJob.setId(java.util.UUID.randomUUID());
        queuedJob.setStatus("QUEUED");
        when(jobRepository.findByStatusIn(anyList())).thenReturn(java.util.List.of(queuedJob));
        Executor executor = mock(Executor.class);

        new DuplicateDeletionTaskService(courseRepository, duplicateManagementService, historyService,
                jobRepository, jdbcTemplate, executor, null).interruptUnfinishedJobs();

        assertEquals("INTERRUPTED", queuedJob.getStatus());
        assertEquals("Application restarted before the job completed; review data before retrying", queuedJob.getError());
        assertNotNull(queuedJob.getFinishedAt());
        verify(jobRepository).save(queuedJob);
        verifyNoInteractions(executor);
    }

    private DuplicateDeletionJobDto startAndCommit(DuplicateDeletionTaskService service) {
        TransactionSynchronizationManager.initSynchronization();
        try {
            DuplicateDeletionJobDto dto = service.startDeleteDuplicateQuestionsInCourseAsync(42L);
            for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCommit();
            }
            return dto;
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}
