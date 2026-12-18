package com.unitbv.myquiz.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.List;

/**
 * Canonical response DTO for question filtering operations.
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class QuestionFilterResponseDto extends BaseFilterDto {
    private List<QuestionDto> questions;
    private String selectedCourse;
    private Long selectedCourseId;
    private Long selectedAuthorId;
    private Long selectedQuestionBankId;
    private QuestionBankDto selectedQuestionBank;
    private String authorName;

    public List<AuthorSummaryDto> getAuthors() {
        return getFilterAuthors();
    }

    public void setAuthors(List<AuthorSummaryDto> authors) {
        setFilterAuthors(authors);
    }

    public List<QuestionBankOptionDto> getQuestionBanks() {
        return getFilterQuestionBanks();
    }

    public void setQuestionBanks(List<QuestionBankOptionDto> questionBanks) {
        setFilterQuestionBanks(questionBanks);
    }

    public List<CourseOptionDto> getAllCourses() {
        return getFilterCourses();
    }

    public void setAllCourses(List<CourseOptionDto> allCourses) {
        setFilterCourses(allCourses);
    }
}
