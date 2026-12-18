package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.api.dto.AuthorDetailsDto;
import com.unitbv.myquiz.api.dto.AuthorDto;
import com.unitbv.myquiz.api.dto.AuthorFilterRequestDto;
import com.unitbv.myquiz.api.dto.AuthorFilterResponseDto;
import com.unitbv.myquiz.api.dto.AuthorFormDataDto;
import com.unitbv.myquiz.api.dto.AuthorSummaryDto;
import com.unitbv.myquiz.api.dto.AuthorUpsertDto;
import com.unitbv.myquiz.api.dto.CourseOptionDto;
import com.unitbv.myquiz.api.dto.QuestionBankOptionDto;
import com.unitbv.myquiz.api.interfaces.AuthorApi;
import com.unitbv.myquiz.api.util.PaginationParams;
import com.unitbv.myquiz.api.util.PaginationSupport;
import com.unitbv.myquiz.app.services.author.AuthorService;
import com.unitbv.myquiz.app.services.course.CourseService;
import com.unitbv.myquiz.app.services.filter.FilterOptionsService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankAuthorService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankService;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/authors")
@CrossOrigin(origins = "${FRONTEND_URL}")
public class AuthorController implements AuthorApi {

    private static final Logger log = LoggerFactory.getLogger(AuthorController.class);

    private final AuthorService authorService;
    private final QuestionBankAuthorService questionBankAuthorService;
    private final QuestionBankService questionBankService;
    private final CourseService courseService;
    private final FilterOptionsService filterOptionsService;

    @Override
    public ResponseEntity<List<AuthorDto>> getAllAuthors() {
        log.info("Getting all authors");
        List<AuthorDto> dtos = authorService.getAllAuthors();
        return ResponseEntity.ok(dtos);
    }

    @Override
    public ResponseEntity<AuthorDto> getAuthorById(Long id) {
        log.info("Getting author by id: {}", id);
        if (id == null) {
            throw new InvalidRequestException("Author id is required");
        }
        AuthorDto dto = authorService.getAuthorById(id);
        if (dto == null) {
            throw authorNotFound(id);
        }
        return ResponseEntity.ok(dto);
    }

    @Override
    public ResponseEntity<AuthorDto> createAuthor(@Valid @RequestBody AuthorUpsertDto authorUpsertDto) {
        if (authorUpsertDto == null) {
            throw new InvalidRequestException("Author payload is required");
        }
        log.info("Creating new author: {}", authorUpsertDto.getName());
        AuthorDto dto = authorService.saveAuthor(authorUpsertDto);
        if (dto == null) {
            throw new InvalidRequestException("Author data is invalid");
        }
        return ResponseEntity.status(201).body(dto);
    }

    @Override
    public ResponseEntity<AuthorDto> updateAuthor(Long id, @Valid @RequestBody AuthorUpsertDto authorUpsertDto) {
        log.info("Updating author id: {}", id);
        if (id == null) {
            throw new InvalidRequestException("Author id is required");
        }
        if (authorUpsertDto == null) {
            throw new InvalidRequestException("Author payload is required");
        }
        AuthorDto dto = authorService.updateAuthor(id, authorUpsertDto);
        if (dto == null) {
            throw authorNotFound(id);
        }
        return ResponseEntity.ok(dto);
    }

    @Override
    public ResponseEntity<Void> deleteAuthor(Long id) {
        log.info("Deleting author id: {}", id);
        if (id == null) {
            throw new InvalidRequestException("Author id is required");
        }
        AuthorDto dto = authorService.getAuthorById(id);
        if (dto == null) {
            throw authorNotFound(id);
        }
        authorService.deleteAuthor(id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<AuthorFilterResponseDto> listAuthors(@Valid @RequestBody AuthorFilterRequestDto filterInput) {
        log.info("AuthorController.listAuthors - filter authors, {}", filterInput);
        if (filterInput == null) {
            filterInput = new AuthorFilterRequestDto();
        }
        AuthorFilterResponseDto authorFilterDto = new AuthorFilterResponseDto();
        List<CourseOptionDto> courses = courseService.getAllCourses().stream().map(CourseOptionDto::from).toList();
        log.info("Available courses: {}", courses);

        Long selectedCourseId = filterInput.getCourseId();
        String selectedCourse = null;
        if (selectedCourseId != null) {
            selectedCourse = courseService.getCourseName(selectedCourseId);
        } else if (filterInput.getCourse() != null) {
            selectedCourse = filterInput.getCourse();
            String selectedCourseName = selectedCourse;
            selectedCourseId = courses.stream()
                    .filter(c -> c.getName() != null && c.getName().equalsIgnoreCase(selectedCourseName))
                    .map(CourseOptionDto::getId)
                    .findFirst()
                    .orElse(null);
        }

        PaginationParams pagination = PaginationSupport.normalize(filterInput.getPage(), filterInput.getPageSize());
        int pageNo = pagination.page();
        int pageSize = pagination.pageSize();
        Long questionBankId = filterInput.getQuestionBankId();
        log.info("Selected courseId: {}, selected course: {}, questionBankId: {}, page {}, pageSize {}", selectedCourseId, selectedCourse, questionBankId, pageNo, pageSize);

        Page<AuthorDto> page = authorService.findPaginatedFiltered(
                selectedCourse, filterInput.getAuthorId(), questionBankId, pageNo, pageSize, "name", "asc");
        log.info("Found {} authors for course {} and questionBankId {}", page.getTotalElements(), selectedCourse, questionBankId);
        List<AuthorDto> authorDtos = page.getContent();

        log.info("Prepared {} author DTOs for response", authorDtos.size());

        List<AuthorSummaryDto> authorList = filterOptionsService.resolveAuthorOptions(questionBankId, selectedCourse);

        // Get question banks list for the selected course
        List<QuestionBankOptionDto> questionBanks = new ArrayList<>();
        if (selectedCourse != null && !selectedCourse.isEmpty()) {
            questionBanks = questionBankService.getQuestionBankInfoByCourse(selectedCourse);
        }

        authorFilterDto.setPage(pageNo);
        authorFilterDto.setAuthors(authorDtos);
        authorFilterDto.setAuthorOptions(authorList);
        authorFilterDto.setCourses(courses);
        authorFilterDto.setSelectedCourse(selectedCourse);
        authorFilterDto.setSelectedCourseId(selectedCourseId);
        authorFilterDto.setQuestionBanks(questionBanks);
        authorFilterDto.setSelectedQuestionBankId(questionBankId);
        authorFilterDto.setTotalElements(page.getTotalElements());
        authorFilterDto.setTotalPages(page.getTotalPages());

        return ResponseEntity.ok(authorFilterDto);
    }

    @Override
    public ResponseEntity<AuthorFormDataDto> getQuestionsForAuthorName(String authorName) {
        log.info("AuthorController.getQuestions - authorName={}", authorName);
        if (authorName == null || authorName.isBlank()) {
            throw new InvalidRequestException("Author name is required");
        }
        AuthorDto author = authorService.getAuthorByName(authorName);
        if (author == null) {
            throw authorNotFound(authorName);
        }
        AuthorFormDataDto authorDataDto = authorService.prepareAuthorData(author.getName());
        return ResponseEntity.ok(authorDataDto);
    }

    @Override
    public ResponseEntity<AuthorFormDataDto> getQuestionsForAuthorId(Long authorId) {
        log.info("AuthorController.getQuestions - authorId={}", authorId);
        if (authorId == null) {
            throw new InvalidRequestException("Author id is required");
        }
        AuthorDto authorDto = authorService.getAuthorById(authorId);
        log.info("AuthorController.getQuestions - author={}", authorDto);
        if (authorDto == null) {
            throw authorNotFound(authorId);
        }
        AuthorFormDataDto authorDataDto = authorService.prepareAuthorData(authorDto.getName());
        return ResponseEntity.ok(authorDataDto);
    }

    @Override
    public ResponseEntity<AuthorDto> getAuthorByName(String name) {
        log.info("Getting author by name: {}", name);
        if (name == null || name.isBlank()) {
            throw new InvalidRequestException("Author name is required");
        }
        AuthorDto dto = authorService.getAuthorByName(name);
        if (dto == null) {
            throw authorNotFound(name);
        }
        return ResponseEntity.ok(dto);
    }

    @Override
    public ResponseEntity<AuthorDetailsDto> getAuthorDetails(Long id) {
        log.info("Getting author details for id: {}", id);
        if (id == null) {
            throw new InvalidRequestException("Author id is required");
        }
        AuthorDetailsDto details = authorService.getAuthorDetails(id);
        if (details == null || details.getAuthor() == null) {
            throw authorNotFound(id);
        }
        return ResponseEntity.ok(details);
    }

    private ResourceNotFoundException authorNotFound(Object identifier) {
        return new ResourceNotFoundException(
                ApiErrorCode.AUTHOR_NOT_FOUND,
                "Author not found: " + identifier);
    }

}
