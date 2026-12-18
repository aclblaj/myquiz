package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.api.dto.CourseDto;
import com.unitbv.myquiz.api.dto.CourseDuplicateRecomputeResultDto;
import com.unitbv.myquiz.api.dto.CourseUpsertDto;
import com.unitbv.myquiz.api.dto.DuplicateDeletionJobDto;
import com.unitbv.myquiz.app.exception.ApiException;
import com.unitbv.myquiz.app.services.course.CourseService;
import com.unitbv.myquiz.app.services.duplicate.DuplicateDeletionTaskService;
import com.unitbv.myquiz.app.services.files.ExportService;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.util.UUID;

@ExtendWith(MockitoExtension.class)
class CourseControllerTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Mock
    private CourseService courseService;
    @Mock
    private ExportService exportService;
    @Mock
    private DuplicateDeletionTaskService duplicateDeletionTaskService;

    @Test
    void findById_propagatesTypedNotFound() {
        when(courseService.findById(42L))
                .thenThrow(new ResourceNotFoundException(ApiErrorCode.COURSE_NOT_FOUND, "internal id=42"));

        ApiException exception = assertThrows(ApiException.class, () -> controller().findById(42L));

        assertEquals(ApiErrorCode.COURSE_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void createCourse_delegatesNullPayloadToService() {
        CourseDto result = new CourseDto();
        when(courseService.createCourseFromInput(null)).thenReturn(result);

        ResponseEntity<CourseDto> response = controller().createCourse(null);

        assertEquals(201, response.getStatusCode().value());
        assertEquals(result, response.getBody());
        verify(courseService).createCourseFromInput(null);
    }

    @Test
    void duplicateDeletionReturnsPersistentJobIdAndRefreshedStatus() {
        UUID jobId = UUID.randomUUID();
        DuplicateDeletionJobDto queued = new DuplicateDeletionJobDto();
        queued.setJobId(jobId);
        queued.setStatus("QUEUED");
        DuplicateDeletionJobDto rejected = new DuplicateDeletionJobDto();
        rejected.setJobId(jobId);
        rejected.setStatus("REJECTED");
        when(duplicateDeletionTaskService.startDeleteDuplicateQuestionsInCourseAsync(42L)).thenReturn(queued);
        when(duplicateDeletionTaskService.getJob(jobId)).thenReturn(rejected);

        ResponseEntity<DuplicateDeletionJobDto> response = controller().deleteDuplicateQuestionsInCourse(42L);

        assertEquals(202, response.getStatusCode().value());
        assertEquals(jobId, response.getBody().getJobId());
        assertEquals("REJECTED", response.getBody().getStatus());
    }

    @Test
    void updateCourse_delegatesNullPayloadToService() {
        ResponseEntity<Void> response = controller().updateCourse(42L, null);

        assertEquals(204, response.getStatusCode().value());
        verify(courseService).updateCourseFromInput(42L, null);
    }

    @Test
    void deleteCourseById_propagatesTypedNotFound() {
        org.mockito.Mockito.doThrow(new ResourceNotFoundException(ApiErrorCode.COURSE_NOT_FOUND, "internal id=42"))
                .when(courseService).deleteCourseById(42L);

        ApiException exception = assertThrows(ApiException.class, () -> controller().deleteCourseById(42L));

        assertEquals(ApiErrorCode.COURSE_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void updateCourse_returnsNoContentAfterServiceSuccess() {
        CourseUpsertDto payload = new CourseUpsertDto();

        ResponseEntity<Void> response = controller().updateCourse(42L, payload);

        assertEquals(204, response.getStatusCode().value());
        verify(courseService).updateCourseFromInput(42L, payload);
    }

    @Test
    void recomputeCourseDuplicates_propagatesTypedNotFound() {
        when(courseService.recomputeDuplicatesForCourse(42L))
                .thenThrow(new ResourceNotFoundException(ApiErrorCode.COURSE_NOT_FOUND, "internal id=42"));

        ApiException exception = assertThrows(ApiException.class,
                () -> controller().recomputeCourseDuplicates(42L));

        assertEquals(ApiErrorCode.COURSE_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void recomputeCourseDuplicates_returnsSuccessfulResult() {
        CourseDuplicateRecomputeResultDto result = new CourseDuplicateRecomputeResultDto();
        when(courseService.recomputeDuplicatesForCourse(42L)).thenReturn(result);

        ResponseEntity<CourseDuplicateRecomputeResultDto> response = controller().recomputeCourseDuplicates(42L);

        assertEquals(200, response.getStatusCode().value());
        assertEquals(result, response.getBody());
    }

    @Test
    void recomputeWithStrategy_requiresScope() {
        ApiException exception = assertThrows(ApiException.class,
                () -> controller().recomputeCourseDuplicatesWithStrategy(
                        null, "levenshtein", null, null));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
    }

    @Test
    void statistics_propagatesTypedNotFound() {
        when(courseService.getDuplicateStatistics(42L))
                .thenThrow(new ResourceNotFoundException(ApiErrorCode.COURSE_NOT_FOUND, "internal id=42"));

        ApiException exception = assertThrows(ApiException.class,
                () -> controller().getDuplicateStatistics(42L, null, null));

        assertEquals(ApiErrorCode.COURSE_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void clearDuplicates_requiresScope() {
        ApiException exception = assertThrows(ApiException.class,
                () -> controller().clearDuplicatesForCourse(null, null, null));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
    }

    @Test
    void deleteHistory_propagatesTypedNotFound() {
        org.mockito.Mockito.doThrow(new ResourceNotFoundException(
                        ApiErrorCode.RESOURCE_NOT_FOUND, "internal history id=42"))
                .when(courseService).deleteRecomputeHistoryEntry(42L);

        ApiException exception = assertThrows(ApiException.class,
                () -> controller().deleteRecomputeHistoryEntry(42L));

        assertEquals(ApiErrorCode.RESOURCE_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void exportWithoutPermissionUsesCentralAccessDeniedError() {
        ApiException exception = assertThrows(ApiException.class,
                () -> controller().exportCourseXml(42L));

        assertEquals(ApiErrorCode.ACCESS_DENIED, exception.getErrorCode());
    }

    @Test
    void exportCourseXml_successKeepsDownloadContract() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "tester", "n/a", java.util.List.of(new SimpleGrantedAuthority("EXPORT_XML"))));
        CourseDto course = new CourseDto();
        course.setCourse("Algorithms & Logic");
        when(courseService.findById(42L)).thenReturn(course);
        when(exportService.generateCourseXml("Algorithms & Logic")).thenReturn("<course/>");

        ResponseEntity<byte[]> response = controller().exportCourseXml(42L);

        assertEquals(200, response.getStatusCode().value());
        assertEquals("application/xml", response.getHeaders().getFirst("Content-Type"));
        assertEquals("attachment; filename=Algorithms___Logic_all_questionBanks.xml",
                response.getHeaders().getFirst("Content-Disposition"));
        assertArrayEquals("<course/>".getBytes(java.nio.charset.StandardCharsets.UTF_8), response.getBody());
    }

    private CourseController controller() {
        return new CourseController(courseService, exportService, duplicateDeletionTaskService);
    }
}
