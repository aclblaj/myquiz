package com.unitbv.myquiz.app.services.author;

import com.unitbv.myquiz.app.services.questionbank.QuestionBankAuthorService;

import com.unitbv.myquiz.app.util.MyUtil;

import com.unitbv.myquiz.api.dto.AuthorDto;
import com.unitbv.myquiz.api.types.QuestionType;
import com.unitbv.myquiz.api.types.TemplateType;
import com.unitbv.myquiz.app.entities.Author;
import com.unitbv.myquiz.app.entities.Question;
import com.unitbv.myquiz.app.entities.QuestionBank;
import com.unitbv.myquiz.app.entities.QuestionBankAuthor;
import com.unitbv.myquiz.app.entities.QuestionError;
import com.unitbv.myquiz.app.mapper.AuthorMapper;
import com.unitbv.myquiz.app.repositories.AuthorRepository;
import com.unitbv.myquiz.app.repositories.QuestionDuplicateRepository;
import com.unitbv.myquiz.app.repositories.QuestionErrorRepository;
import com.unitbv.myquiz.app.repositories.QuestionRepository;
import com.unitbv.myquiz.app.specifications.AuthorSpecification;
import com.unitbv.myquiz.app.specifications.QuestionSpecification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Calculates author question, error, and duplicate statistics. */
@Service
public class AuthorStatisticsService {
    private static final Logger log = LoggerFactory.getLogger(AuthorStatisticsService.class);

    private final AuthorRepository authorRepository;
    private final QuestionRepository questionRepository;
    private final QuestionBankAuthorService questionBankAuthorService;
    private final QuestionErrorRepository questionErrorRepository;
    private final QuestionDuplicateRepository questionDuplicateRepository;
    private final AuthorMapper authorMapper;

    public AuthorStatisticsService(AuthorRepository authorRepository,
                                   QuestionRepository questionRepository,
                                   QuestionBankAuthorService questionBankAuthorService,
                                   QuestionErrorRepository questionErrorRepository,
                                   QuestionDuplicateRepository questionDuplicateRepository,
                                   AuthorMapper authorMapper) {
        this.authorRepository = authorRepository;
        this.questionRepository = questionRepository;
        this.questionBankAuthorService = questionBankAuthorService;
        this.questionErrorRepository = questionErrorRepository;
        this.questionDuplicateRepository = questionDuplicateRepository;
        this.authorMapper = authorMapper;
    }

    @Transactional(readOnly = true)
    public List<AuthorDto> getAllAuthors() {
        List<Author> authors = authorRepository.findAll();
        if (authors.isEmpty()) {
            return List.of();
        }

        List<Long> authorIds = authors.stream().map(Author::getId).filter(java.util.Objects::nonNull).toList();
        Map<Long, List<QuestionBankAuthor>> linksByAuthor = new HashMap<>();
        for (List<Long> idBatch : batches(authorIds)) {
            questionBankAuthorService.getQuestionBankAuthorsByAuthorIds(idBatch)
                    .forEach(link -> linksByAuthor.computeIfAbsent(link.getAuthor().getId(), ignored -> new ArrayList<>()).add(link));
        }

        List<Long> questionBankAuthorIds = linksByAuthor.values().stream().flatMap(List::stream)
                .map(QuestionBankAuthor::getId).filter(java.util.Objects::nonNull).toList();
        Map<Long, List<Question>> questionsByLink = new HashMap<>();
        for (List<Long> idBatch : batches(questionBankAuthorIds)) {
            questionRepository.findAllByQuestionBankAuthor_IdIn(idBatch)
                    .forEach(question -> questionsByLink.computeIfAbsent(question.getQuestionBankAuthor().getId(), ignored -> new ArrayList<>()).add(question));
        }

        Set<Long> allQuestionIds = questionsByLink.values().stream().flatMap(List::stream)
                .map(Question::getId).filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        Set<Long> duplicateQuestionIds = findQuestionIdsWithDuplicates(allQuestionIds);

        return authors.stream().map(author -> {
            AuthorDto dto = authorMapper.toDto(author);
            List<QuestionBankAuthor> authorLinks = linksByAuthor.getOrDefault(author.getId(), List.of());
            List<Question> questions = authorLinks.stream().map(QuestionBankAuthor::getId)
                    .filter(java.util.Objects::nonNull)
                    .flatMap(linkId -> questionsByLink.getOrDefault(linkId, List.of()).stream()).toList();
            long mcCount = questions.stream().filter(q -> q.getType() == QuestionType.MULTICHOICE).count();
            long tfCount = questions.stream().filter(q -> q.getType() == QuestionType.TRUEFALSE).count();
            long duplicateCount = questions.stream().map(Question::getId).filter(duplicateQuestionIds::contains).distinct().count();
            dto.setNumberOfMultipleChoiceQuestions(mcCount);
            dto.setNumberOfTrueFalseQuestions(tfCount);
            dto.setNumberOfQuestions(mcCount + tfCount);
            dto.setNumberOfDuplicates(duplicateCount);
            return dto;
        }).toList();
    }

    @Transactional(readOnly = true)
    public AuthorDto getAuthorWithQuestionBankStats(Long authorId, String courseName) {
        if (authorId == null) return null;
        Author author = authorRepository.findById(authorId).orElse(null);
        if (author == null) return null;
        AuthorDto authorDto = authorMapper.toDto(author);

        long mcCount = 0L;
        long tfCount = 0L;
        long errorCount = 0L;
        Set<Long> questionIds = new HashSet<>();

        for (QuestionBankAuthor questionBankAuthor : questionBankAuthorService.getQuestionBankAuthorsForAuthorId(authorId)) {
            QuestionBankAuthorStats stats = collectQuestionBankAuthorStats(questionBankAuthor, courseName);
            if (stats != null) {
                mcCount += stats.mcCount();
                tfCount += stats.tfCount();
                errorCount += stats.errorCount();
                questionIds.addAll(stats.questionIds());

                authorDto.setQuestionBankName(stats.questionBank().getName());
                authorDto.setTemplateType(questionBankAuthor.getTemplateType() != null ? questionBankAuthor.getTemplateType().toString() : TemplateType.Other.toString());
                authorDto.setCourse(stats.questionBank().getCourseName());

                log.atInfo().log("Author '{}', QuestionBank '{}', Course '{}': MCQ count = {}, TF count = {}", author.getName(), stats.questionBank().getName(), stats.questionBank().getCourseName(), stats.mcCount(), stats.tfCount());
            }
        }

        authorDto.setNumberOfMultipleChoiceQuestions(mcCount);
        authorDto.setNumberOfTrueFalseQuestions(tfCount);
        authorDto.setNumberOfQuestions(mcCount + tfCount);
        authorDto.setNumberOfErrors(errorCount);
        authorDto.setNumberOfDuplicates((long) findQuestionIdsWithDuplicates(questionIds).size());
        return authorDto;
    }

    /** Includes question and error totals for every author-bank link, including links with no bank. */
    @Transactional(readOnly = true)
    public AuthorDto getAuthorDtoWithAllQuestionBanks(String name) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }

        Author author = authorRepository.findOne(AuthorSpecification.byName(name)).orElse(null);
        if (author == null) return null;
        AuthorDto authorDto = authorMapper.toDto(author);
        for (QuestionBankAuthor questionBankAuthor : questionBankAuthorService.getQuestionBankAuthorsForAuthorId(author.getId())) {
            List<Question> questions = getQuestionBankAuthorQuestions(questionBankAuthor);
            long mcCount = questions.stream().filter(q -> q.getType() == QuestionType.MULTICHOICE).count();
            long tfCount = questions.stream().filter(q -> q.getType() == QuestionType.TRUEFALSE).count();
            authorDto.setNumberOfMultipleChoiceQuestions(authorDto.getNumberOfMultipleChoiceQuestions() + mcCount);
            authorDto.setNumberOfTrueFalseQuestions(authorDto.getNumberOfTrueFalseQuestions() + tfCount);
            authorDto.setNumberOfErrors(authorDto.getNumberOfErrors() + getQuestionBankAuthorQuestionErrors(questionBankAuthor).size());
            authorDto.setNumberOfQuestions(authorDto.getNumberOfQuestions() + mcCount + tfCount);

            QuestionBank questionBank = getQuestionBankFromAuthorLink(questionBankAuthor);
            if (questionBank != null) {
                authorDto.setQuestionBankName(questionBank.getName());
                authorDto.setTemplateType(questionBankAuthor.getTemplateType() != null ? questionBankAuthor.getTemplateType().toString() : TemplateType.Other.toString());
                authorDto.setCourse(questionBank.getCourseName());
            }
        }
        return authorDto;
    }

    private QuestionBankAuthorStats collectQuestionBankAuthorStats(QuestionBankAuthor questionBankAuthor, String courseName) {
        QuestionBank questionBank = getQuestionBankFromAuthorLink(questionBankAuthor);
        boolean includeByCourse = questionBank != null
                && ((courseName == null || courseName.isBlank())
                || (questionBank.getCourse() != null && questionBank.getCourseName().equalsIgnoreCase(courseName)));
        if (!includeByCourse) {
            return null;
        }

        List<Question> questions = getQuestionBankAuthorQuestions(questionBankAuthor);
        long mcCount = questions.stream().filter(q -> q.getType() == QuestionType.MULTICHOICE).count();
        long tfCount = questions.stream().filter(q -> q.getType() == QuestionType.TRUEFALSE).count();
        long errorCount = getQuestionBankAuthorQuestionErrors(questionBankAuthor).size();
        Set<Long> questionIds = new HashSet<>();
        questions.stream().map(Question::getId).filter(java.util.Objects::nonNull).forEach(questionIds::add);
        return new QuestionBankAuthorStats(questionBank, mcCount, tfCount, errorCount, questionIds);
    }

    private List<List<Long>> batches(List<Long> ids) {
        final int batchSize = 500;
        List<Long> source = ids == null ? List.of() : ids;
        List<List<Long>> batches = new ArrayList<>();
        for (int start = 0; start < source.size(); start += batchSize) {
            batches.add(source.subList(start, Math.min(start + batchSize, source.size())));
        }
        return batches;
    }

    private Set<Long> findQuestionIdsWithDuplicates(Set<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> duplicateIds = new HashSet<>();
        List<Long> ids = List.copyOf(questionIds);
        for (List<Long> idBatch : batches(ids)) {
            questionDuplicateRepository.findByQuestionIdInOrDuplicateQuestionIdIn(idBatch, idBatch).forEach(link -> {
                Long firstId = link.getQuestion().getId();
                Long secondId = link.getDuplicateQuestion().getId();
                if (questionIds.contains(firstId)) duplicateIds.add(firstId);
                if (questionIds.contains(secondId)) duplicateIds.add(secondId);
            });
        }
        return duplicateIds;
    }

    private List<Question> getQuestionBankAuthorQuestions(QuestionBankAuthor questionBankAuthor) {
        return questionRepository.findAll(QuestionSpecification.byQuestionBankAuthorId(questionBankAuthor.getId()));
    }

    private List<QuestionError> getQuestionBankAuthorQuestionErrors(QuestionBankAuthor questionBankAuthor) {
        return questionErrorRepository.findByQuestionQuestionBankAuthorId(questionBankAuthor.getId()).stream()
                .filter(error -> !MyUtil.isDuplicateValidationError(error.getDescription()))
                .toList();
    }

    private QuestionBank getQuestionBankFromAuthorLink(QuestionBankAuthor questionBankAuthor) {
        QuestionBank questionBank = questionBankAuthor.getQuestionBank();
        return questionBank != null ? questionBank
                : questionBankAuthorService.getQuestionBankForAuthorLink(questionBankAuthor);
    }

    private record QuestionBankAuthorStats(QuestionBank questionBank, long mcCount, long tfCount,
                                           long errorCount, Set<Long> questionIds) {
    }
}
