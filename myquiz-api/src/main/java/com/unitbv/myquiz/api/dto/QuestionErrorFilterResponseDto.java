package com.unitbv.myquiz.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Canonical response DTO for question error filtering operations.
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
public class QuestionErrorFilterResponseDto extends BaseFilterDto {
    private String course;
    private Long selectedCourseId;
    private String authorName;
    private Long selectedQuestionBankId;
    private List<QuestionErrorDto> questionErrors;
    private ArrayList<String> authorNames;
    private Map<String, List<QuestionErrorDto>> questionErrorsByAuthor;

    public List<CourseOptionDto> getCourses() {
        return getFilterCourses();
    }

    public void setCourses(List<CourseOptionDto> courses) {
        setFilterCourses(courses);
    }

    public List<QuestionBankOptionDto> getQuestionBanks() {
        return getFilterQuestionBanks();
    }

    public void setQuestionBanks(List<QuestionBankOptionDto> questionBanks) {
        setFilterQuestionBanks(questionBanks);
    }
}
