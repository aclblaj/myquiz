package com.unitbv.myquiz.app.services.filter;

import com.unitbv.myquiz.app.services.author.AuthorService;
import com.unitbv.myquiz.app.services.course.CourseService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankAuthorService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankService;

import com.unitbv.myquiz.api.dto.AuthorSummaryDto;
import com.unitbv.myquiz.api.dto.CourseOptionDto;
import com.unitbv.myquiz.api.dto.QuestionBankOptionDto;
import com.unitbv.myquiz.api.dto.QuestionFilterResponseDto;
import com.unitbv.myquiz.api.dto.QuestionBankDto;
import com.unitbv.myquiz.app.entities.QuestionBank;
import com.unitbv.myquiz.app.mapper.AuthorMapper;
import com.unitbv.myquiz.app.repositories.QuestionBankRepository;
import com.unitbv.myquiz.app.specifications.QuestionBankSpecification;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Shared service for resolving author, course, and question-bank filter options
 * used by both question-list and author-list filtering endpoints.
 * <p>
 * Resolution rules:
 * 1. If a question bank is selected, only authors that contributed to that
 *    question bank are returned.
 * 2. Otherwise, if a course is selected, only authors that contributed to
 *    that course are returned.
 * 3. Otherwise, all authors are returned.
 */
@Service
@RequiredArgsConstructor
public class FilterOptionsService {
    private static final Logger log = LoggerFactory.getLogger(FilterOptionsService.class);

    private final AuthorService authorService;
    private final QuestionBankService questionBankService;
    private final QuestionBankAuthorService questionBankAuthorService;
    private final AuthorMapper authorMapper;
    private final CourseService courseService;
    private final QuestionBankRepository questionBankRepository;

    /**
     * Resolves the list of authors that should be displayed in the Author
     * filter dropdown, scoped by the given question bank and/or course selection.
     *
     * @param questionBankId the selected question bank id, or null if none selected
     * @param selectedCourse the selected course name, or null if none selected
     * @return list of author options matching the current filter scope
     */
    public List<AuthorSummaryDto> resolveAuthorOptions(Long questionBankId, String selectedCourse) {
        if (questionBankId != null) {
            List<AuthorSummaryDto> byQuestionBank = resolveAuthorsByQuestionBank(questionBankId);
            if (byQuestionBank != null) {
                return byQuestionBank;
            }
        }

        if (selectedCourse != null && !selectedCourse.isBlank()) {
            List<AuthorSummaryDto> byCourse = questionBankAuthorService.getAuthorDtosByCourse(selectedCourse);
            return byCourse != null ? byCourse : new ArrayList<>();
        }

        List<AuthorSummaryDto> all = authorService.getAllAuthorsBasic();
        return all != null ? all : new ArrayList<>();
    }

    /** Populates the course, author, and question-bank dropdowns for question filtering. */
    public void populateQuestionFilterMetadata(QuestionFilterResponseDto response, String selectedCourse) {
        response.setAllCourses(courseService.getAllCourses().stream().map(CourseOptionDto::from).toList());

        if (selectedCourse != null) {
            List<AuthorSummaryDto> authors = authorService.getAuthorsByCourse(selectedCourse);
            response.setAuthors(authors != null ? authors : new ArrayList<>());

            List<QuestionBankOptionDto> questionBanks = questionBankRepository.findAll(
                            QuestionBankSpecification.byCourse(selectedCourse))
                    .stream()
                    .map(this::toQuestionBankOption)
                    .sorted(Comparator.comparing(
                            QuestionBankOptionDto::getName,
                            Comparator.nullsLast(String::compareToIgnoreCase)))
                    .toList();
            response.setQuestionBanks(questionBanks);
            return;
        }

        List<AuthorSummaryDto> authors = authorService.getAllAuthorsBasic();
        response.setAuthors(authors != null ? authors : new ArrayList<>());

        List<QuestionBankOptionDto> questionBanks = questionBankRepository.findAll().stream()
                .map(this::toQuestionBankOption)
                .sorted(Comparator.comparing(
                        QuestionBankOptionDto::getCourse,
                        Comparator.nullsLast(String::compareToIgnoreCase))
                        .thenComparing(
                                QuestionBankOptionDto::getName,
                                Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();
        response.setQuestionBanks(questionBanks);
    }

    private QuestionBankOptionDto toQuestionBankOption(QuestionBank questionBank) {
        return new QuestionBankOptionDto(
                questionBank.getId(),
                questionBank.getName(),
                questionBank.getCourseName());
    }

    private List<AuthorSummaryDto> resolveAuthorsByQuestionBank(Long questionBankId) {
        try {
            QuestionBankDto questionBankDto = questionBankService.getQuestionBankById(questionBankId);
            if (questionBankDto == null || questionBankDto.getAuthors() == null || questionBankDto.getAuthors().isEmpty()) {
                return new ArrayList<>();
            }
            return questionBankDto.getAuthors().stream()
                    .map(authorMapper::toSummaryDto)
                    .toList();
        } catch (Exception e) {
            log.warn("Unable to resolve authors for questionBankId {}", questionBankId, e);
            return new ArrayList<>();
        }
    }
}
