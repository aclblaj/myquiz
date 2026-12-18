package com.unitbv.myquiz.app.upload.application.support;

import com.unitbv.myquiz.api.dto.ArchiveFolderItemDto;
import com.unitbv.myquiz.api.dto.ArchiveFolderUploadResultDto;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ArchiveFolderResultSupportTest {

    @Test
    void failedItemUsesControlledMessageInsteadOfExceptionDetails() {
        ArchiveFolderResultSupport support = new ArchiveFolderResultSupport();
        ArchiveFolderUploadResultDto result = new ArchiveFolderUploadResultDto();
        ArchiveFolderItemDto item = new ArchiveFolderItemDto();

        support.markFailed(result, item, new IllegalStateException("database password"));

        assertEquals(ArchiveFolderResultSupport.MSG_FAILED_TO_PROCESS, item.getMessage());
        assertEquals(1, result.getFailedArchives());
    }
}
