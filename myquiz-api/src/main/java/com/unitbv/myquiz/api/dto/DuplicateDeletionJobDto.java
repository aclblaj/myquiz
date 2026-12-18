package com.unitbv.myquiz.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@NoArgsConstructor
@Schema(description = "Persistent lifecycle state for asynchronous duplicate deletion")
public class DuplicateDeletionJobDto {
    private UUID jobId;
    private Long courseId;
    private String courseName;
    private String status;
    private String error;
    private OffsetDateTime createdAt;
    private OffsetDateTime startedAt;
    private OffsetDateTime finishedAt;
    private Long historyId;
}
