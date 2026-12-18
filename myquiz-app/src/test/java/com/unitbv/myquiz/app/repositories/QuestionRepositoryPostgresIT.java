package com.unitbv.myquiz.app.repositories;

import com.unitbv.myquiz.app.entities.Author;
import com.unitbv.myquiz.app.entities.Course;
import com.unitbv.myquiz.app.exception.ApiException;
import com.unitbv.myquiz.app.services.admin.DataCleanupService;
import com.unitbv.myquiz.app.services.duplicate.DuplicateDeletionTaskService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.mock.web.MockMultipartFile;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.sql.Connection;
import java.sql.Statement;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = "myquiz.tasks.delete-exact-duplicates.core-pool-size=2")
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class QuestionRepositoryPostgresIT {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.4")
            .withDatabaseName("myquiz_test")
            .withUsername("myquiz_test")
            .withPassword("myquiz_test");

    @Autowired
    private DataSource dataSource;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private AuthorRepository authorRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataCleanupService dataCleanupService;

    @Autowired
    private DuplicateDeletionTaskService duplicateDeletionTaskService;

    @Autowired
    @Qualifier("deleteExactDuplicatesTaskExecutor")
    private ThreadPoolTaskExecutor deleteJobExecutor;

    @DynamicPropertySource
    static void configurePostgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", POSTGRES::getDriverClassName);
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.sql.init.mode", () -> "never");
    }

    @Test
    void connectsToPostgresAndExecutesNativeRepositoryQuery() throws SQLException {
        try (var connection = dataSource.getConnection()) {
            assertEquals("PostgreSQL", connection.getMetaData().getDatabaseProductName());
        }

        assertEquals("UTF8", questionRepository.getEncoding());
    }

    @Test
    void persistsAndDeletesEntityUsingPostgresSequence() {
        Author author = authorRepository.save(new Author("PostgreSQL integration author", "PGIT"));
        try {
            assertNotNull(author.getId());
            assertEquals("PostgreSQL integration author", authorRepository.findById(author.getId())
                    .orElseThrow()
                    .getName());
        } finally {
            if (author.getId() != null) {
                authorRepository.deleteById(author.getId());
            }
        }
    }

    @Test
    void sqlBackupRoundTripsBusinessRowsAndSequencesOnPostgres() {
        Author author = authorRepository.save(new Author("PostgreSQL backup author", "PG-BACKUP"));
        Long originalId = author.getId();
        try {
            String backup = dataCleanupService.exportNonAuthDataAsSql();
            assertTrue(backup.contains("INSERT INTO author ("));
            assertTrue(backup.contains("SELECT setval('author_seq'"));

            authorRepository.deleteById(originalId);
            MockMultipartFile file = new MockMultipartFile(
                    "file", "backup.sql", "application/sql", backup.getBytes(StandardCharsets.UTF_8));
            dataCleanupService.importNonAuthDataFromSql(file);

            assertEquals("PostgreSQL backup author", authorRepository.findById(originalId).orElseThrow().getName());
            Author nextAuthor = authorRepository.save(new Author("PostgreSQL sequence after restore", "PG2"));
            assertTrue(nextAuthor.getId() > originalId, "Import must restore the author sequence position");
        } finally {
            authorRepository.deleteAll();
        }
    }

    @Test
    void cleanupReturnsConflictAndPreservesBusinessDataWhenPostgresHasActiveDeletionJob() {
        Course course = courseRepository.save(new Course(null, "PGIT-cleanup-" + UUID.randomUUID(), null, null, null,
                new java.util.HashSet<>(), null, null));
        UUID jobId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO duplicate_deletion_job (id, course_id, course_name, status, created_at)
                VALUES (?, ?, ?, 'RUNNING', ?)
                """, jobId, course.getId(), course.getCourse(), OffsetDateTime.now());

        ApiException conflict = assertThrows(ApiException.class,
                dataCleanupService::deleteAllDataExceptUsersRolesPermissions);

        assertEquals("CONFLICT", conflict.getErrorCode().name());
        assertTrue(courseRepository.existsById(course.getId()));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM duplicate_deletion_job WHERE id = ? AND status = 'RUNNING'", Long.class, jobId));
    }

    @Test
    void realJobCreationAndCleanupSerializeAndActiveQueuedJobIsPreserved() throws Exception {
        CountDownLatch workersStarted = new CountDownLatch(2);
        CountDownLatch releaseWorkers = new CountDownLatch(1);
        for (int worker = 0; worker < 2; worker++) {
            deleteJobExecutor.execute(() -> {
                workersStarted.countDown();
                try {
                    releaseWorkers.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            });
        }

        Course course = courseRepository.save(new Course(null, "PGIT-queued-job-" + UUID.randomUUID(), null, null, null,
                new java.util.HashSet<>(), null, null));
        ExecutorService operations = Executors.newFixedThreadPool(2);
        try (Connection lockHolder = dataSource.getConnection(); Statement statement = lockHolder.createStatement()) {
            assertTrue(workersStarted.await(5, TimeUnit.SECONDS), "Both worker threads must be occupied before enqueueing the real job");
            lockHolder.setAutoCommit(false);
            statement.execute("LOCK TABLE public.duplicate_deletion_job IN SHARE ROW EXCLUSIVE MODE");

            Future<com.unitbv.myquiz.api.dto.DuplicateDeletionJobDto> jobFuture = operations.submit(
                    () -> duplicateDeletionTaskService.startDeleteDuplicateQuestionsInCourseAsync(course.getId()));
            awaitPendingJobTableLocks(1, TimeUnit.SECONDS.toMillis(5));
            Future<?> cleanupFuture = operations.submit(dataCleanupService::deleteAllDataExceptUsersRolesPermissions);
            awaitPendingJobTableLocks(2, TimeUnit.SECONDS.toMillis(5));

            lockHolder.commit();
            var job = jobFuture.get(5, TimeUnit.SECONDS);
            ExecutionException cleanupFailure = assertThrows(ExecutionException.class,
                    () -> cleanupFuture.get(5, TimeUnit.SECONDS));
            assertTrue(cleanupFailure.getCause() instanceof ApiException);
            ApiException conflict = (ApiException) cleanupFailure.getCause();

            assertEquals("CONFLICT", conflict.getErrorCode().name());
            assertTrue(courseRepository.existsById(course.getId()));
            assertEquals("QUEUED", duplicateDeletionTaskService.getJob(job.getJobId()).getStatus());
        } finally {
            releaseWorkers.countDown();
            operations.shutdownNow();
        }

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        String finalStatus = duplicateDeletionTaskService.getLatestJob(course.getId()).getStatus();
        while (("QUEUED".equals(finalStatus) || "RUNNING".equals(finalStatus)) && System.nanoTime() < deadline) {
            Thread.sleep(20);
            finalStatus = duplicateDeletionTaskService.getLatestJob(course.getId()).getStatus();
        }
        assertTrue("SUCCEEDED".equals(finalStatus) || "FAILED".equals(finalStatus),
                "The released integration-test worker must finish instead of leaking into shutdown");
    }

    private void awaitPendingJobTableLocks(int expectedWaiters, long timeoutMs) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        while (System.nanoTime() < deadline) {
            Long waiters = jdbcTemplate.queryForObject("""
                    SELECT COUNT(*)
                    FROM pg_stat_activity
                    WHERE wait_event_type = 'Lock'
                      AND query LIKE 'LOCK TABLE public.duplicate_deletion_job%'
                    """, Long.class);
            if (waiters != null && waiters >= expectedWaiters) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("Expected " + expectedWaiters + " service lock requests to wait concurrently");
    }
}
