package com.unitbv.myquiz.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "Acknowledgement for a question-improvement request; it does not mean processing has started")
public class QuestionImprovementAcknowledgementDto {
    @Schema(description = "Acknowledgement message")
    private String message;

    @Schema(description = "Question IDs included in the request")
    private List<Long> questionIds;

    @Schema(description = "Time the request was acknowledged")
    private OffsetDateTime timestamp;

    public QuestionImprovementAcknowledgementDto() {
    }

    public QuestionImprovementAcknowledgementDto(String message, List<Long> questionIds, OffsetDateTime timestamp) {
        this.message = message;
        this.questionIds = questionIds == null ? null : List.copyOf(questionIds);
        this.timestamp = timestamp;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public List<Long> getQuestionIds() {
        return questionIds;
    }

    public void setQuestionIds(List<Long> questionIds) {
        this.questionIds = questionIds == null ? null : List.copyOf(questionIds);
    }

    public OffsetDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(OffsetDateTime timestamp) {
        this.timestamp = timestamp;
    }
}
