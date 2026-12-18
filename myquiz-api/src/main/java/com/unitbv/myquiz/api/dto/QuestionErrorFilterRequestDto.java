package com.unitbv.myquiz.api.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import jakarta.validation.constraints.Size;

/**
 * Canonical request DTO for question error filtering operations.
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class QuestionErrorFilterRequestDto extends BaseFilterRequestDto {
    @Size(max = 200, message = "Author cannot exceed 200 characters")
    @JsonAlias("selectedAuthor")
    private String author;
}
