package com.unitbv.myquiz.app.services.duplicate;

import com.unitbv.myquiz.app.util.MyUtil;

import com.unitbv.myquiz.api.dto.QuestionDto;
import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.app.entities.Question;
import com.unitbv.myquiz.app.entities.QuestionDuplicate;
import com.unitbv.myquiz.app.entities.QuestionError;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.mapper.QuestionDtoEnricher;
import com.unitbv.myquiz.app.mapper.QuestionMapper;
import com.unitbv.myquiz.app.repositories.QuestionDuplicateRepository;
import com.unitbv.myquiz.app.repositories.QuestionErrorRepository;
import com.unitbv.myquiz.app.repositories.QuestionRepository;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class QuestionDuplicateLinkService {

    private static final Logger logger = LoggerFactory.getLogger(QuestionDuplicateLinkService.class);

    private final QuestionRepository questionRepository;
    private final QuestionDuplicateRepository questionDuplicateRepository;
    private final QuestionErrorRepository questionErrorRepository;
    private final QuestionMapper questionMapper;
    private final QuestionDtoEnricher questionDtoEnricher;

    public QuestionDuplicateLinkService(
            QuestionRepository questionRepository,
            QuestionDuplicateRepository questionDuplicateRepository,
            QuestionErrorRepository questionErrorRepository,
            QuestionMapper questionMapper,
            QuestionDtoEnricher questionDtoEnricher) {
        this.questionRepository = questionRepository;
        this.questionDuplicateRepository = questionDuplicateRepository;
        this.questionErrorRepository = questionErrorRepository;
        this.questionMapper = questionMapper;
        this.questionDtoEnricher = questionDtoEnricher;
    }

    @Transactional(readOnly = true)
    public QuestionDto getQuestionDuplicates(Long questionId) {
        Question question = questionRepository.findById(questionId).orElse(null);
        if (question == null) {
            return null;
        }

        List<QuestionDuplicate> duplicateLinks = questionDuplicateRepository
                .findByQuestionIdOrDuplicateQuestionId(questionId, questionId);
        logger.debug("Fetching duplicates for question id={}, no duplicates {}, no errors {}",
                questionId, duplicateLinks.size(), question.getQuestionErrors().size());
        QuestionDto dto = questionMapper.toDto(question);
        questionDtoEnricher.enrichWithErrors(dto, question, duplicateLinks);
        return dto;
    }

    @Transactional
    @CacheEvict(value = {"questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    public void removeDuplicateAssociations(Long questionId) {
        if (questionId == null) {
            return;
        }

        List<QuestionDuplicate> links = questionDuplicateRepository
                .findByQuestionIdOrDuplicateQuestionId(questionId, questionId);
        Set<Long> affectedQuestionIds = new LinkedHashSet<>();
        affectedQuestionIds.add(questionId);
        for (QuestionDuplicate link : links) {
            if (link.getQuestion() != null && link.getQuestion().getId() != null) {
                affectedQuestionIds.add(link.getQuestion().getId());
            }
            if (link.getDuplicateQuestion() != null && link.getDuplicateQuestion().getId() != null) {
                affectedQuestionIds.add(link.getDuplicateQuestion().getId());
            }
        }

        long removedLinks = questionDuplicateRepository
                .deleteByQuestionIdOrDuplicateQuestionId(questionId, questionId);
        if (removedLinks > 0) {
            questionDuplicateRepository.flush();
        }
        cleanupDuplicateErrors(affectedQuestionIds);
    }

    @Transactional
    @CacheEvict(value = {"questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    public long removeAllDuplicateAssociationsForQuestion(Long questionId) {
        if (questionId == null) {
            logger.atWarn().log("removeAllDuplicateAssociationsForQuestion called with null questionId");
            return 0;
        }
        List<QuestionDuplicate> links = questionDuplicateRepository
                .findByQuestionIdOrDuplicateQuestionId(questionId, questionId);
        Set<Long> affectedQuestionIds = new LinkedHashSet<>();
        for (QuestionDuplicate link : links) {
            affectedQuestionIds.add(link.getQuestion().getId());
            affectedQuestionIds.add(link.getDuplicateQuestion().getId());
        }
        affectedQuestionIds.remove(questionId);

        long removedLinks = questionDuplicateRepository
                .deleteByQuestionIdOrDuplicateQuestionId(questionId, questionId);
        if (removedLinks > 0) {
            questionDuplicateRepository.flush();
        }
        logger.atInfo().addArgument(questionId).addArgument(removedLinks)
                .log("Removed {} links, {} total, for question {}");
        cleanupDuplicateErrors(affectedQuestionIds);
        return removedLinks;
    }

    @Transactional
    @CacheEvict(value = {"questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    public long removeSpecificDuplicateAssociations(Long questionId, List<Long> duplicateIds) {
        logger.atInfo().addArgument(questionId).addArgument(duplicateIds)
                .log("Removing specific duplicate associations for question {}: {}");
        if (questionId == null || duplicateIds == null || duplicateIds.isEmpty()) {
            logger.atWarn().addArgument(questionId)
                    .log("removeSpecificDuplicateAssociations called with null questionId or empty duplicateIds for question {}");
            return 0;
        }

        Set<Long> affectedQuestionIds = new LinkedHashSet<>();
        affectedQuestionIds.add(questionId);
        long removedLinks = 0;
        for (Long duplicateId : duplicateIds) {
            if (duplicateId == null) {
                continue;
            }
            affectedQuestionIds.add(duplicateId);
            removedLinks += questionDuplicateRepository
                    .deleteByQuestionIdAndDuplicateQuestionId(questionId, duplicateId);
            removedLinks += questionDuplicateRepository
                    .deleteByQuestionIdAndDuplicateQuestionId(duplicateId, questionId);
        }

        if (removedLinks > 0) {
            questionDuplicateRepository.flush();
        }
        logger.atInfo().addArgument(removedLinks).addArgument(duplicateIds.size())
                .log("Removed {} of {} requested duplicate links");
        cleanupDuplicateErrors(affectedQuestionIds);
        return removedLinks;
    }

    @Transactional
    @CacheEvict(value = {"questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    public void markDuplicateResolved(Long duplicateLinkId) {
        logger.atInfo().addArgument(duplicateLinkId).log("Marking duplicate link {} as resolved");
        if (duplicateLinkId == null) {
            logger.atWarn().log("markDuplicateResolved called with null duplicateLinkId");
            throw new InvalidRequestException("Duplicate link ID cannot be null");
        }
        QuestionDuplicate link = questionDuplicateRepository.findById(duplicateLinkId)
                .orElseThrow(() -> new ResourceNotFoundException(ApiErrorCode.RESOURCE_NOT_FOUND,
                        "Duplicate link not found with id: " + duplicateLinkId));

        String previousStatus = link.getStatus();
        if (ControllerSettings.DUPLICATE_STATUS_RESOLVED.equals(previousStatus)) {
            logger.atWarn().addArgument(duplicateLinkId).log("Duplicate link {} is already resolved");
        }
        link.setStatus(ControllerSettings.DUPLICATE_STATUS_RESOLVED);
        questionDuplicateRepository.save(link);
        logger.atInfo().addArgument(duplicateLinkId).addArgument(previousStatus)
                .addArgument(ControllerSettings.DUPLICATE_STATUS_RESOLVED)
                .log("Duplicate link {} status transitioned from {} to {}");
    }

    private void cleanupDuplicateErrors(Set<Long> questionIds) {
        if (questionIds == null || questionIds.isEmpty()) {
            return;
        }

        List<Long> cleanupCandidateIds = new ArrayList<>();
        for (Long questionId : questionIds) {
            if (isEligibleForDuplicateErrorCleanup(questionId)) {
                cleanupCandidateIds.add(questionId);
            }
        }
        if (cleanupCandidateIds.isEmpty()) {
            return;
        }

        long removedTitleErrors = questionErrorRepository
                .deleteByQuestionIdInAndDescriptionStartingWith(
                        cleanupCandidateIds, MyUtil.REFORMULATE_QUESTION_TITLE_ALREADY_EXISTS);
        long removedAnswerErrors = questionErrorRepository
                .deleteByQuestionIdInAndDescriptionStartingWith(
                        cleanupCandidateIds, MyUtil.REFORMULATE_QUESTION_ANSWER_ALREADY_EXISTS);
        logger.atDebug().addArgument(cleanupCandidateIds.size()).addArgument(removedTitleErrors)
                .addArgument(removedAnswerErrors)
                .log("Duplicate-error cleanup finished for {} questions; removed title errors={}, answer errors={}");
    }

    private boolean isEligibleForDuplicateErrorCleanup(Long questionId) {
        return questionId != null && questionDuplicateRepository
                .countByQuestionIdOrDuplicateQuestionId(questionId, questionId) == 0;
    }
}
