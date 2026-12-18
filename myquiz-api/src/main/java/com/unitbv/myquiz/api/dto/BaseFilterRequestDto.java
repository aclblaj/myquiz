package com.unitbv.myquiz.api.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/** Shared course and question-bank filters used by list endpoints. */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class BaseFilterRequestDto extends PaginationRequestDto {
    @Size(max = 200, message = "Course cannot exceed 200 characters")
    @JsonAlias("selectedCourse")
    private String course;

    @Positive(message = "Course ID must be positive")
    @JsonAlias("selectedCourseId")
    private Long courseId;

    @Positive(message = "Question bank ID must be positive")
    @JsonAlias({"selectedQuestionBankId", "questionBank"})
    private Long questionBankId;
}
