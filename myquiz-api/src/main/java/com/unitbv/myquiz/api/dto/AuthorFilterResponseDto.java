package com.unitbv.myquiz.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.util.List;

/**
 * Canonical response DTO for author filtering operations.
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
public class AuthorFilterResponseDto extends BaseFilterDto {
    private List<AuthorDto> authors;
    private String selectedCourse;
    private Long selectedCourseId;
    private Long selectedQuestionBankId;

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

    public List<AuthorSummaryDto> getAuthorList() {
        return getFilterAuthors();
    }

    public void setAuthorList(List<AuthorSummaryDto> authorList) {
        setFilterAuthors(authorList);
    }

    public List<AuthorSummaryDto> getAuthorOptions() {
        return getFilterAuthors();
    }

    public void setAuthorOptions(List<AuthorSummaryDto> authorOptions) {
        setFilterAuthors(authorOptions);
    }
}
