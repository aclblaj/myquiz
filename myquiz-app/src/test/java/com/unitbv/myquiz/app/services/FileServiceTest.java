package com.unitbv.myquiz.app.services;

import com.unitbv.myquiz.app.services.files.FileService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FileServiceTest {

    private Path tempDir;

    @AfterEach
    void tearDown() throws IOException {
        if (tempDir != null && Files.exists(tempDir)) {
            try (Stream<Path> paths = Files.walk(tempDir)) {
                paths.sorted(java.util.Comparator.reverseOrder())
                        .forEach(path -> {
                            try {
                                Files.deleteIfExists(path);
                            } catch (IOException ignored) {
                                // Best-effort cleanup for test artifacts.
                            }
                        });
            }
        }
    }

    @Test
    void initFileServiceImpl_usesConfiguredUploadDirectory() throws IOException {
        tempDir = Files.createTempDirectory("file-service-config-");

        FileService service = new FileService();
        ReflectionTestUtils.setField(service, "configuredUploadDir", tempDir.toString());

        service.initFileServiceImpl();

        Path expectedRoot = tempDir.resolve(FileService.UPLOAD_FOLDER);
        assertEquals(expectedRoot.toString(), service.getRootDir());
        assertTrue(Files.isDirectory(expectedRoot));
    }

    @Test
    void uploadFile_stripsEmbeddedDirectoriesFromOriginalFilename() throws IOException {
        tempDir = Files.createTempDirectory("file-service-upload-");

        FileService service = new FileService();
        ReflectionTestUtils.setField(service, "rootDir", tempDir.toString());

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "nested/folder/report.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "content".getBytes()
        );

        String savedPath = service.uploadFile(file);

        assertTrue(savedPath.endsWith("_report.xlsx"));
        assertTrue(Files.exists(Path.of(savedPath)));
    }

    @Test
    void uploadFile_closesMultipartInputStream() throws IOException {
        tempDir = Files.createTempDirectory("file-service-upload-stream-");

        FileService service = new FileService();
        ReflectionTestUtils.setField(service, "rootDir", tempDir.toString());

        AtomicBoolean closed = new AtomicBoolean();
        MockMultipartFile file = new MockMultipartFile("archive", "questions.zip", "application/zip", "zip".getBytes()) {
            @Override
            public InputStream getInputStream() throws IOException {
                return new FilterInputStream(super.getInputStream()) {
                    @Override
                    public void close() throws IOException {
                        closed.set(true);
                        super.close();
                    }
                };
            }
        };

        service.uploadFile(file);

        assertTrue(closed.get());
    }

    @Test
    void removeAllFiles_deletesNestedDirectoriesAndFiles() throws IOException {
        tempDir = Files.createTempDirectory("file-service-cleanup-");
        Path nestedDir = tempDir.resolve("a").resolve("b");
        Files.createDirectories(nestedDir);
        Files.writeString(nestedDir.resolve("test.txt"), "sample");
        Files.writeString(tempDir.resolve("root.txt"), "sample");

        FileService service = new FileService();
        service.removeAllFiles(tempDir.toString());

        assertTrue(Files.isDirectory(tempDir));
        try (Stream<Path> remaining = Files.list(tempDir)) {
            assertFalse(remaining.findFirst().isPresent());
        }
    }

    @Test
    void prepareExtractionDirectory_createsAnIsolatedDirectoryForEachArchive() throws IOException {
        tempDir = Files.createTempDirectory("file-service-zip-isolation-");
        Path archive = Files.createFile(tempDir.resolve("archive.zip"));
        FileService service = new FileService();

        Path first = ReflectionTestUtils.invokeMethod(service, "prepareExtractionDirectory", archive);
        Path second = ReflectionTestUtils.invokeMethod(service, "prepareExtractionDirectory", archive);

        assertNotEquals(first, second);
        assertEquals(tempDir, first.getParent());
        assertEquals(tempDir, second.getParent());
    }

    @Test
    void unzipAndRenameExcelFiles_mapsArchiveLimitsToPayloadTooLarge() throws IOException {
        tempDir = Files.createTempDirectory("file-service-zip-limit-");
        Path archive = tempDir.resolve("archive.zip");
        try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(archive))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("author/question.xlsx"));
            zip.write("content".getBytes());
            zip.closeEntry();
        }

        FileService service = new FileService();
        ReflectionTestUtils.setField(service, "maxArchiveEntries", 0);

        com.unitbv.myquiz.app.exception.ApiException exception = assertThrows(
                com.unitbv.myquiz.app.exception.ApiException.class,
                () -> service.unzipAndRenameExcelFiles(archive, Files.createDirectory(tempDir.resolve("output")))
        );

        assertEquals(com.unitbv.myquiz.error.contract.ApiErrorCode.PAYLOAD_TOO_LARGE, exception.getErrorCode());
    }

    @Test
    void unzipAndRenameExcelFilesMapsZipSlipToValidationError() throws IOException {
        tempDir = Files.createTempDirectory("file-service-zip-slip-");
        Path archive = tempDir.resolve("archive.zip");
        try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(archive))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("../outside.xlsx"));
            zip.write("content".getBytes());
            zip.closeEntry();
        }

        FileService service = new FileService();
        ReflectionTestUtils.setField(service, "maxArchiveEntries", 500);
        com.unitbv.myquiz.app.exception.ApiException exception = assertThrows(
                com.unitbv.myquiz.app.exception.ApiException.class,
                () -> service.unzipAndRenameExcelFiles(archive, Files.createDirectory(tempDir.resolve("output")))
        );

        assertEquals(com.unitbv.myquiz.error.contract.ApiErrorCode.INVALID_ARGUMENT, exception.getErrorCode());
    }
}
