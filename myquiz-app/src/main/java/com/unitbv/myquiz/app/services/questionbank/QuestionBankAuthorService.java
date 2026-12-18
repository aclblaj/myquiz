package com.unitbv.myquiz.app.services.questionbank;

import com.unitbv.myquiz.api.dto.AuthorDto;
import com.unitbv.myquiz.api.dto.AuthorSummaryDto;
import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.app.entities.Author;
import com.unitbv.myquiz.app.entities.QuestionBank;
import com.unitbv.myquiz.app.entities.QuestionBankAuthor;
import com.unitbv.myquiz.app.mapper.AuthorMapper;
import com.unitbv.myquiz.app.repositories.QuestionBankAuthorRepository;
import com.unitbv.myquiz.app.repositories.QuestionBankRepository;
import com.unitbv.myquiz.app.specifications.QuestionBankAuthorSpecification;
import com.unitbv.myquiz.app.specifications.QuestionBankSpecification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class QuestionBankAuthorService {
    private static final Logger logger = LoggerFactory.getLogger(QuestionBankAuthorService.class);

    private final QuestionBankAuthorRepository questionBankAuthorRepository;
    private final QuestionBankRepository questionBankRepository;
    private final AuthorMapper authorMapper;

    @Autowired
    public QuestionBankAuthorService(QuestionBankAuthorRepository questionBankAuthorRepository,
                                     QuestionBankRepository questionBankRepository,
                                     AuthorMapper authorMapper) {
        this.questionBankAuthorRepository = questionBankAuthorRepository;
        this.questionBankRepository = questionBankRepository;
        this.authorMapper = authorMapper;
    }

    @CacheEvict(value = {"allQuestionBankInfo", "questionBankInfoByCourse", "authorsByCourse"}, allEntries = true)
    @Transactional
    public QuestionBankAuthor saveQuestionBankAuthor(QuestionBankAuthor questionBankAuthor) {
        return questionBankAuthorRepository.save(questionBankAuthor);
    }

    @CacheEvict(value = {"allQuestionBankInfo", "questionBankInfoByCourse", "authorsByCourse", "questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    @Transactional
    public void deleteAll() {
        questionBankAuthorRepository.deleteAll();
    }

    public List<QuestionBankAuthor> getQuestionBankAuthorsForAuthorName(String authorName) {
        // Input validation
        if (authorName == null || authorName.isBlank()) {
            logger.atWarn().log("Author name is null or empty");
            return List.of();
        }

        return questionBankAuthorRepository.findAll(QuestionBankAuthorSpecification.hasAuthorName(authorName));
    }

    public List<QuestionBankAuthor> getQuestionBankAuthorsForAuthorId(Long authorId) {
        // Input validation
        if (authorId == null) {
            throw new IllegalArgumentException("Author ID cannot be null");
        }

        return questionBankAuthorRepository.findAll(QuestionBankAuthorSpecification.hasAuthorId(authorId));
    }

    public List<QuestionBankAuthor> getQuestionBankAuthorsByAuthorIds(Collection<Long> authorIds) {
        if (authorIds == null || authorIds.isEmpty()) {
            return List.of();
        }
        return questionBankAuthorRepository.findAllByAuthor_IdIn(authorIds);
    }

    public boolean hasQuestionBankAuthorsForAuthorId(Long authorId) {
        if (authorId == null) {
            throw new IllegalArgumentException("Author ID cannot be null");
        }
        return questionBankAuthorRepository.existsByAuthor_Id(authorId);
    }

    public QuestionBank getQuestionBankForAuthorLink(QuestionBankAuthor questionBankAuthor) {
        if (questionBankAuthor == null) {
            return null;
        }
        return questionBankRepository.findOne(QuestionBankSpecification.byQuestionBankAuthorId(questionBankAuthor.getId())).orElse(null);
    }

    @CacheEvict(value = {"allQuestionBankInfo", "questionBankInfoByCourse", "authorsByCourse", "questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    @Transactional
    public void deleteQuestionBankAuthorsByIds(List<Long> idsQA) {
        // Input validation
        if (idsQA == null || idsQA.isEmpty()) {
            logger.atWarn().log("No IDs provided for deletion");
            return;
        }

        questionBankAuthorRepository.deleteAllById(idsQA);
    }

    public List<QuestionBankAuthor> getQuestionBankAuthorsWithQuestionsByQuestionBankId(Long questionBankId) {
        // Input validation
        if (questionBankId == null) {
            throw new IllegalArgumentException("QuestionBank ID cannot be null");
        }

        return questionBankAuthorRepository.findAll(QuestionBankAuthorSpecification.hasQuestionBankId(questionBankId).and(QuestionBankAuthorSpecification.fetchQuestions()));
    }

    public Optional<QuestionBankAuthor> getQuestionBankAuthorByQuestionBankIdAndAuthorId(Long questionBankId, Long authorId) {
        // Input validation
        if (questionBankId == null) {
            throw new IllegalArgumentException("QuestionBank ID cannot be null");
        }
        if (authorId == null) {
            throw new IllegalArgumentException("Author ID cannot be null");
        }

        return questionBankAuthorRepository.findOne(QuestionBankAuthorSpecification.byQuestionBankAndAuthor(questionBankId, authorId));
    }

    public Set<String> getAuthorNames(Long questionBankId) {
        // Input validation
        if (questionBankId == null) {
            logger.atWarn().log("QuestionBank ID is null");
            return Set.of(ControllerSettings.UNKNOWN);
        }

        List<QuestionBankAuthor> questionBankAuthors = questionBankAuthorRepository.findAll(
                QuestionBankAuthorSpecification.hasQuestionBankId(questionBankId).and(QuestionBankAuthorSpecification.fetchAuthor()));

        if (questionBankAuthors.isEmpty()) {
            return Set.of(ControllerSettings.UNKNOWN);
        }

        return questionBankAuthors.stream().map(qa -> qa.getAuthor() != null ? qa.getAuthor().getName() : ControllerSettings.UNKNOWN).collect(Collectors.toSet());
    }

    public Set<AuthorDto> getAuthorDtos(Long questionBankId) {
        // Input validation
        if (questionBankId == null) {
            throw new IllegalArgumentException("QuestionBank ID cannot be null");
        }

        return questionBankAuthorRepository.findAll(QuestionBankAuthorSpecification.hasQuestionBankId(questionBankId).and(QuestionBankAuthorSpecification.fetchAuthor())).stream().map(qa -> {
            if (qa.getAuthor() != null) {
                return authorMapper.toDto(qa.getAuthor());
            }
            AuthorDto dto = new AuthorDto();
            dto.setName(ControllerSettings.UNKNOWN);
            return dto;
        }).collect(Collectors.toSet());
    }

    public List<AuthorSummaryDto> getAuthorDtosByCourse(String course) {
        var specification = QuestionBankAuthorSpecification.fetchAuthor();
        if (course != null && !course.isBlank()) {
            specification = QuestionBankAuthorSpecification.hasCourse(course).and(specification);
        }
        List<QuestionBankAuthor> questionBankAuthors = questionBankAuthorRepository.findAll(specification);

        // Use a Map to collect distinct authors based on author ID, then convert to sorted List
        return questionBankAuthors.stream().filter(qa -> qa.getAuthor() != null) // Filter out null authors
                                  .collect(Collectors.toMap(
                                          qa -> qa.getAuthor().getId(), // Key: author ID (ensures uniqueness)
                                          qa -> authorMapper.toSummaryDto(qa.getAuthor()),
                                          (existing, replacement) -> existing // Keep first occurrence if duplicate
                                  )).values().stream().sorted((a1, a2) -> {
                    String name1 = a1.getName() != null ? a1.getName() : "";
                    String name2 = a2.getName() != null ? a2.getName() : "";
                    return name1.compareToIgnoreCase(name2);
                }).toList();
    }

    /**
     * Get all distinct authors who contributed questions to a specific questionBank.
     * Used for duplicate validation after bulk uploads.
     *
     * @param questionBankId The questionBank ID
     * @return List of Author entities
     */
    public List<Author> getAuthorsForQuestionBank(Long questionBankId) {
        // Input validation
        if (questionBankId == null) {
            throw new IllegalArgumentException("QuestionBank ID cannot be null");
        }

        List<QuestionBankAuthor> questionBankAuthors = questionBankAuthorRepository.findAll(
                QuestionBankAuthorSpecification.hasQuestionBankId(questionBankId).and(QuestionBankAuthorSpecification.fetchAuthor()));

        // Use LinkedHashSet for O(n) performance and maintain insertion order
        LinkedHashSet<Author> authorsSet = new LinkedHashSet<>();
        for (QuestionBankAuthor qa : questionBankAuthors) {
            if (qa.getAuthor() != null) {
                authorsSet.add(qa.getAuthor());
            }
        }

        return new ArrayList<>(authorsSet);
    }
}
