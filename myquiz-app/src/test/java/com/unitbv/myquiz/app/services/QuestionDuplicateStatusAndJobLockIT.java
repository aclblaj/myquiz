package com.unitbv.myquiz.app.services;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class QuestionDuplicateStatusAndJobLockIT {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.4")
            .withDatabaseName("myquiz_duplicate_migration_test")
            .withUsername("myquiz_test")
            .withPassword("myquiz_test");

    @BeforeEach
    void resetPublicSchema() throws SQLException {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA public CASCADE");
            statement.execute("CREATE SCHEMA public");
        }
    }

    @AfterEach
    void cleanPublicSchema() throws SQLException {
        resetPublicSchema();
    }

    @Test
    void cleanBusinessSchemaDeclaresNonNullDefaultAndCheckedDuplicateStatus() throws Exception {
        executeSqlFile("init-business-database.sql", true);

        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            try (ResultSet result = statement.executeQuery("""
                    SELECT column_default, is_nullable
                    FROM information_schema.columns
                    WHERE table_schema = 'public' AND table_name = 'question_duplicate' AND column_name = 'status'
                    """)) {
                assertTrue(result.next());
                assertTrue(result.getString("column_default").contains("OPEN"));
                assertEquals("NO", result.getString("is_nullable"));
            }
            assertTrue(constraintExists(connection, "question_duplicate_status_check"));
        }
    }

    @Test
    void statusPatchBackfillsLegacyRowsAndCanBeAppliedRepeatedly() throws Exception {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE public.question_duplicate (id bigint PRIMARY KEY)");
            statement.execute("INSERT INTO public.question_duplicate (id) VALUES (1), (2)");
        }

        executeSqlFile("add-question-duplicate-status.sql", false);
        executeSqlFile("add-question-duplicate-status.sql", false);

        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            try (ResultSet result = statement.executeQuery("SELECT id, status FROM public.question_duplicate ORDER BY id")) {
                assertTrue(result.next());
                assertEquals(1L, result.getLong("id"));
                assertEquals("OPEN", result.getString("status"));
                assertTrue(result.next());
                assertEquals(2L, result.getLong("id"));
                assertEquals("OPEN", result.getString("status"));
                assertFalse(result.next());
            }

            statement.execute("INSERT INTO public.question_duplicate (id) VALUES (3)");
            try (ResultSet result = statement.executeQuery("SELECT status FROM public.question_duplicate WHERE id = 3")) {
                assertTrue(result.next());
                assertEquals("OPEN", result.getString(1));
            }

            assertThrows(SQLException.class,
                    () -> statement.execute("UPDATE public.question_duplicate SET status = 'ARCHIVED' WHERE id = 1"));
        }
    }

    @Test
    void patchedExistingSchemaStartsHibernateWithValidate() throws Exception {
        executeSqlFile("init-business-database.sql", true);
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE public.question_duplicate DROP CONSTRAINT question_duplicate_status_check");
            statement.execute("ALTER TABLE public.question_duplicate DROP COLUMN status");
        }
        executeSqlFile("add-question-duplicate-status.sql", false);

        LocalContainerEntityManagerFactoryBean entityManagerFactory = new LocalContainerEntityManagerFactoryBean();
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("org.postgresql.Driver");
        dataSource.setUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        entityManagerFactory.setDataSource(dataSource);
        entityManagerFactory.setPackagesToScan("com.unitbv.myquiz.app.entities");
        entityManagerFactory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        Properties properties = new Properties();
        properties.setProperty("hibernate.hbm2ddl.auto", "validate");
        properties.setProperty("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect");
        entityManagerFactory.setJpaProperties(properties);
        try {
            entityManagerFactory.afterPropertiesSet();
            assertNotNull(entityManagerFactory.getObject());
        } finally {
            entityManagerFactory.destroy();
        }
    }

    @Test
    void jobCreationAndCleanupTableLocksSerializeAndCleanupSeesCommittedActiveJob() throws Exception {
        try (Connection setup = connect(); Statement statement = setup.createStatement()) {
            statement.execute("""
                    CREATE TABLE public.duplicate_deletion_job (
                        id bigint PRIMARY KEY,
                        status character varying(20) NOT NULL
                    )
                    """);
        }

        try (Connection jobCreation = connect(); Connection cleanup = connect(); Connection observer = connect();
             ExecutorService executor = Executors.newSingleThreadExecutor()) {
            jobCreation.setAutoCommit(false);
            cleanup.setAutoCommit(false);
            try (Statement statement = jobCreation.createStatement()) {
                statement.execute("LOCK TABLE public.duplicate_deletion_job IN SHARE ROW EXCLUSIVE MODE");
                statement.execute("INSERT INTO public.duplicate_deletion_job (id, status) VALUES (1, 'QUEUED')");
            }

            CountDownLatch cleanupStarted = new CountDownLatch(1);
            long cleanupPid = backendPid(cleanup);
            Future<Long> cleanupActiveJobCount = executor.submit(() -> {
                cleanupStarted.countDown();
                try (Statement statement = cleanup.createStatement()) {
                    statement.execute("LOCK TABLE public.duplicate_deletion_job IN SHARE ROW EXCLUSIVE MODE");
                    try (ResultSet result = statement.executeQuery(
                            "SELECT COUNT(*) FROM public.duplicate_deletion_job WHERE status IN ('QUEUED', 'RUNNING')")) {
                        assertTrue(result.next());
                        return result.getLong(1);
                    }
                }
            });

            assertTrue(cleanupStarted.await(5, TimeUnit.SECONDS));
            awaitLockWait(observer, cleanupPid, Duration.ofSeconds(5));
            assertFalse(cleanupActiveJobCount.isDone());

            jobCreation.commit();
            assertEquals(1L, cleanupActiveJobCount.get(5, TimeUnit.SECONDS));
            cleanup.rollback();
        }
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private void executeSqlFile(String fileName, boolean removePsqlDirectives) throws Exception {
        Path file = repositoryRoot().resolve("data").resolve(fileName);
        String sql = Files.readString(file, StandardCharsets.UTF_8);
        if (removePsqlDirectives) {
            sql = sql.replaceAll("(?m)^\\\\(?:un)?restrict[^\\r\\n]*(?:\\r?\\n|$)", "");
        }
        try (Connection connection = connect()) {
            ScriptUtils.executeSqlScript(connection, new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8), fileName));
        }
    }

    private Path repositoryRoot() {
        Path workingDirectory = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        Path current = workingDirectory;
        while (current != null) {
            if (Files.isDirectory(current.resolve("data")) && Files.isRegularFile(current.resolve("pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Could not locate repository root from " + workingDirectory);
    }

    private boolean constraintExists(Connection connection, String constraintName) throws SQLException {
        try (var statement = connection.prepareStatement(
                "SELECT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = ? AND conrelid = 'public.question_duplicate'::regclass)")) {
            statement.setString(1, constraintName);
            try (ResultSet result = statement.executeQuery()) {
                assertTrue(result.next());
                return result.getBoolean(1);
            }
        }
    }

    private long backendPid(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery("SELECT pg_backend_pid()")) {
            assertTrue(result.next());
            return result.getLong(1);
        }
    }

    private void awaitLockWait(Connection observer, long backendPid, Duration timeout) throws Exception {
        Instant deadline = Instant.now().plus(timeout);
        while (Instant.now().isBefore(deadline)) {
            try (var statement = observer.prepareStatement(
                    "SELECT wait_event_type FROM pg_stat_activity WHERE pid = ?")) {
                statement.setLong(1, backendPid);
                try (ResultSet result = statement.executeQuery()) {
                    if (result.next() && "Lock".equals(result.getString(1))) {
                        return;
                    }
                }
            }
            Thread.yield();
        }
        throw new AssertionError("Cleanup transaction did not wait for the job-creation table lock");
    }
}
