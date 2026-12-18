package com.unitbv.myquiz.app.mapper;

import com.unitbv.myquiz.api.dto.QuestionDto;
import com.unitbv.myquiz.api.dto.QuestionDuplicateDto;
import com.unitbv.myquiz.api.dto.QuestionErrorDto;
import com.unitbv.myquiz.app.entities.Question;
import com.unitbv.myquiz.app.entities.QuestionDuplicate;
import com.unitbv.myquiz.app.entities.QuestionError;
import com.unitbv.myquiz.app.util.MyUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Helper class to enrich QuestionDto with error and duplicate information.
 */
@Component
public final class QuestionDtoEnricher {

    private static final Logger logger = LoggerFactory.getLogger(QuestionDtoEnricher.class);

    private final QuestionDuplicateMapper questionDuplicateMapper;

    @Autowired
    public QuestionDtoEnricher(QuestionDuplicateMapper questionDuplicateMapper) {
        this.questionDuplicateMapper = questionDuplicateMapper;
    }

    public void enrichWithErrors(QuestionDto dto, Question question) {
        enrichWithErrors(dto, question, null);
    }

    public void enrichWithErrors(QuestionDto dto, Question question, List<QuestionDuplicate> duplicateLinks) {
        Objects.requireNonNull(dto, "dto");
        Objects.requireNonNull(question, "question");

        List<QuestionErrorDto> errorDtos = new ArrayList<>();
        if (question.getQuestionErrors() != null && !question.getQuestionErrors().isEmpty()) {
            for (QuestionError qe : question.getQuestionErrors()) {
                if (qe.getDescription() != null && !MyUtil.isDuplicateValidationError(qe.getDescription())) {
                    QuestionErrorDto errorDto = new QuestionErrorDto(
                        qe.getId(),
                        qe.getDescription(),
                        qe.getRowNumber()
                    );
                    errorDtos.add(errorDto);
                }
            }
        }
        dto.setErrors(errorDtos);
        logger.debug("Enriched question {} with {} errors", question.getId(), errorDtos.size());
        enrichWithDuplicates(dto, question, duplicateLinks);
    }

    public void enrichWithDuplicates(QuestionDto dto, Question question) {
        enrichWithDuplicates(dto, question, null);
    }

    public void enrichWithDuplicates(QuestionDto dto, Question question, List<QuestionDuplicate> duplicateLinks) {
        Objects.requireNonNull(dto, "dto");
        Objects.requireNonNull(question, "question");
        if (duplicateLinks != null) {
            List<QuestionDuplicateDto> duplicateDtos = duplicateLinks.stream()
                    .map(duplicate -> toDuplicateDtoForQuestion(duplicate, question.getId()))
                    .filter(Objects::nonNull)
                    .toList();
            dto.setDuplicates(duplicateDtos);
            dto.setDuplicateCount(duplicateDtos.size());
            logger.debug("Enriched question {} with {} duplicates", question.getId(), duplicateDtos.size());
            return;
        }
        logger.debug("Enriching question {} with duplicates, {} duplicated links",
                     question.getId(),
                     question.getDuplicateLinks() != null ? question.getDuplicateLinks().size() : 0
        );
        // Enrich with duplicates from both directions
        List<QuestionDuplicateDto> duplicateDtos = new ArrayList<>();
        if (question.getDuplicateLinks() != null) {
            question.getDuplicateLinks().stream()
                    .map(duplicate -> toDuplicateDtoForQuestion(duplicate, question.getId()))
                    .filter(Objects::nonNull)
                    .forEach(duplicateDtos::add);
        }
        if (question.getDuplicateOfLinks() != null) {
            question.getDuplicateOfLinks().stream()
                    .map(duplicate -> toDuplicateDtoForQuestion(duplicate, question.getId()))
                    .filter(Objects::nonNull)
                    .forEach(duplicateDtos::add);
        }
        logger.debug("Enriched question {} with {} duplicates", question.getId(), duplicateDtos.size());
        dto.setDuplicates(duplicateDtos);
        dto.setDuplicateCount(duplicateDtos.size());
    }

    private QuestionDuplicateDto toDuplicateDtoForQuestion(QuestionDuplicate duplicate, Long questionId) {
        if (duplicate == null || questionId == null
                || duplicate.getQuestion() == null || duplicate.getDuplicateQuestion() == null) {
            return null;
        }
        Long firstQuestionId = duplicate.getQuestion().getId();
        Long secondQuestionId = duplicate.getDuplicateQuestion().getId();
        if (questionId.equals(firstQuestionId)) {
            return questionDuplicateMapper.toDuplicateDto(duplicate, duplicate.getDuplicateQuestion());
        }
        if (questionId.equals(secondQuestionId)) {
            return questionDuplicateMapper.toDuplicateDto(duplicate, duplicate.getQuestion());
        }
        return null;
    }

    public void enrichListWithErrors(List<QuestionDto> dtos, List<Question> questions) {
        if (dtos == null || questions == null) {
            throw new IllegalArgumentException("DTO and entity lists must not be null");
        }
        if (dtos.size() != questions.size()) {
            throw new IllegalArgumentException("DTO and entity lists must have the same size");
        }

        for (int i = 0; i < dtos.size(); i++) {
            enrichWithErrors(dtos.get(i), questions.get(i));
        }
    }
}

