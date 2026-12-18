package com.unitbv.myquiz.app.services.question;

import com.unitbv.myquiz.app.services.author.AuthorService;
import com.unitbv.myquiz.app.services.course.CourseService;

import com.unitbv.myquiz.api.dto.AuthorDto;
import com.unitbv.myquiz.api.dto.AuthorUpsertDto;
import com.unitbv.myquiz.api.dto.QuestionUpsertDto;
import com.unitbv.myquiz.app.entities.Author;
import com.unitbv.myquiz.app.entities.Question;
import com.unitbv.myquiz.app.entities.QuestionBank;
import com.unitbv.myquiz.app.entities.QuestionBankAuthor;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.repositories.AuthorRepository;
import com.unitbv.myquiz.app.repositories.QuestionBankAuthorRepository;
import com.unitbv.myquiz.app.repositories.QuestionBankRepository;
import com.unitbv.myquiz.app.specifications.QuestionBankAuthorSpecification;
import com.unitbv.myquiz.app.specifications.QuestionBankSpecification;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class QuestionAssignmentService {

    private final AuthorService authorService;
    private final CourseService courseService;
    private final AuthorRepository authorRepository;
    private final QuestionBankRepository questionBankRepository;
    private final QuestionBankAuthorRepository questionBankAuthorRepository;

    public QuestionAssignmentService(
            AuthorService authorService,
            CourseService courseService,
            AuthorRepository authorRepository,
            QuestionBankRepository questionBankRepository,
            QuestionBankAuthorRepository questionBankAuthorRepository) {
        this.authorService = authorService;
        this.courseService = courseService;
        this.authorRepository = authorRepository;
        this.questionBankRepository = questionBankRepository;
        this.questionBankAuthorRepository = questionBankAuthorRepository;
    }

    @Transactional
    @CacheEvict(value = {"allQuestionBankInfo", "questionBankInfoByCourse", "authorsByCourse"}, allEntries = true)
    public void assignQuestionBankAuthor(
            QuestionUpsertDto questionDto,
            Question question,
            QuestionBankAuthor fallbackQuestionBankAuthor) {
        Author author = resolveAuthor(questionDto, fallbackQuestionBankAuthor);
        QuestionBank questionBank = resolveQuestionBank(questionDto);
        if (author != null) {
            question.setQuestionBankAuthor(getOrCreateQuestionBankAuthor(questionBank, author));
        }
    }

    private QuestionBankAuthor getOrCreateQuestionBankAuthor(QuestionBank questionBank, Author author) {
        Optional<QuestionBankAuthor> existing = questionBankAuthorRepository.findOne(
                QuestionBankAuthorSpecification.byQuestionBankAndAuthor(questionBank.getId(), author.getId()));
        if (existing.isPresent()) {
            return existing.get();
        }

        QuestionBankAuthor association = new QuestionBankAuthor();
        association.setQuestionBank(questionBank);
        association.setAuthor(author);
        return questionBankAuthorRepository.save(association);
    }

    private Author resolveAuthor(QuestionUpsertDto questionDto, QuestionBankAuthor fallbackQuestionBankAuthor) {
        Author createdOrFound = createOrFindAuthor(questionDto.getAuthor());
        if (createdOrFound != null) {
            return createdOrFound;
        }
        return fallbackQuestionBankAuthor != null ? fallbackQuestionBankAuthor.getAuthor() : null;
    }

    private Author createOrFindAuthor(AuthorUpsertDto authorInfo) {
        String authorName = authorInfo != null ? authorInfo.getName() : null;
        if (authorName == null || authorName.isBlank()) {
            return null;
        }

        AuthorDto authorDto = authorService.getAuthorByName(authorName);
        if (authorDto == null) {
            authorDto = new AuthorDto();
            authorDto.setName(authorName);
            authorDto.setInitials(authorInfo.getInitials() != null && !authorInfo.getInitials().isBlank()
                    ? authorInfo.getInitials()
                    : authorService.extractInitials(authorName));
            authorDto = authorService.saveAuthorDto(authorDto);
        }
        return authorRepository.findById(authorDto.getId()).orElse(null);
    }

    private QuestionBank resolveQuestionBank(QuestionUpsertDto questionDto) {
        if (questionDto.getQuestionBankId() != null) {
            return questionBankRepository.findById(questionDto.getQuestionBankId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "QuestionBank not found for id: " + questionDto.getQuestionBankId()));
        }

        String courseName = questionDto.getCourse() == null ? null : questionDto.getCourse().trim();
        String bankName = questionDto.getQuestionBankName() == null
                ? null
                : questionDto.getQuestionBankName().trim();
        if (courseName == null || courseName.isBlank()) {
            throw new InvalidRequestException("Course cannot be null or empty");
        }
        if (bankName == null || bankName.isBlank()) {
            throw new InvalidRequestException("Question bank name cannot be null or empty");
        }

        List<QuestionBank> courseBanks = questionBankRepository.findAll(
                QuestionBankSpecification.byCourse(courseName));
        Optional<QuestionBank> matchingBank = courseBanks.stream()
                .filter(bank -> bank.getName() != null && bank.getName().equalsIgnoreCase(bankName))
                .findFirst();
        if (matchingBank.isPresent()) {
            return matchingBank.get();
        }

        QuestionBank newBank = new QuestionBank();
        newBank.setCourse(courseService.getOrCreateCourseEntity(courseName));
        newBank.setName(bankName);
        return questionBankRepository.save(newBank);
    }
}
