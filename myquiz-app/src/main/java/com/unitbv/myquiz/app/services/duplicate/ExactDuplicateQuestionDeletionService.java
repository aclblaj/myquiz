package com.unitbv.myquiz.app.services.duplicate;

import com.unitbv.myquiz.api.types.QuestionType;
import com.unitbv.myquiz.app.entities.Question;
import com.unitbv.myquiz.app.repositories.QuestionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class ExactDuplicateQuestionDeletionService {

    private static final Logger logger = LoggerFactory.getLogger(ExactDuplicateQuestionDeletionService.class);
    private static final int ANSWER_COUNT = 4;

    private final QuestionRepository questionRepository;
    private final QuestionDuplicateLinkService duplicateLinkService;

    public ExactDuplicateQuestionDeletionService(
            QuestionRepository questionRepository,
            QuestionDuplicateLinkService duplicateLinkService) {
        this.questionRepository = questionRepository;
        this.duplicateLinkService = duplicateLinkService;
    }

    /** Deletes exact title and answer matches, keeping the first question in each title group. */
    @CacheEvict(value = {"questions", "allQuestions", "questionsByQuestionBank", "questionsByAuthor", "questionsByAuthorName"}, allEntries = true)
    @Transactional
    public int deleteExactDuplicates(List<Question> courseQuestions) {
        if (courseQuestions == null || courseQuestions.isEmpty()) {
            logger.atWarn().log("No questions provided for duplicate deletion");
            return 0;
        }

        int deletedCount = 0;
        Map<String, List<Question>> groupedByTitle = new HashMap<>();
        for (Question question : courseQuestions) {
            if (question != null && question.getTitle() != null) {
                groupedByTitle.computeIfAbsent(question.getTitle().trim(), key -> new ArrayList<>())
                        .add(question);
            }
        }

        for (Map.Entry<String, List<Question>> entry : groupedByTitle.entrySet()) {
            List<Question> group = entry.getValue();
            if (group.size() <= 1) {
                continue;
            }

            Question keepQuestion = group.get(0);
            List<Question> duplicates = new ArrayList<>();
            for (int i = 1; i < group.size(); i++) {
                Question candidate = group.get(i);
                if (areExactlyDuplicate(keepQuestion, candidate)) {
                    duplicates.add(candidate);
                }
            }

            for (Question duplicate : duplicates) {
                try {
                    duplicateLinkService.removeAllDuplicateAssociationsForQuestion(duplicate.getId());
                    questionRepository.delete(duplicate);
                    deletedCount++;
                    logger.atInfo().addArgument(duplicate.getId()).addArgument(keepQuestion.getId())
                            .addArgument(entry.getKey())
                            .log("Deleted duplicate question id={} (keeping id={}) with title '{}'");
                } catch (Exception e) {
                    logger.atError().setCause(e).addArgument(duplicate.getId()).addArgument(entry.getKey())
                            .log("Error deleting duplicate question id={} with title '{}': {}");
                }
            }
        }

        if (deletedCount > 0) {
            logger.atInfo().addArgument(deletedCount)
                    .log("Duplicate question deletion completed: {} questions deleted");
        }
        return deletedCount;
    }

    private boolean areExactlyDuplicate(Question left, Question right) {
        if (left == null || right == null
                || !Objects.equals(left.getTitle(), right.getTitle())
                || !Objects.equals(left.getType(), right.getType())) {
            return false;
        }

        if (left.getType() == QuestionType.MULTICHOICE) {
            return areMultichoiceAnswersExactlyDuplicate(left, right);
        }
        if (left.getType() == QuestionType.TRUEFALSE) {
            return areTrueFalseAnswersExactlyDuplicate(left, right);
        }
        return false;
    }

    private boolean areMultichoiceAnswersExactlyDuplicate(Question left, Question right) {
        Set<String> leftAnswers = new HashSet<>(Arrays.asList(
                left.getResponse1(), left.getResponse2(), left.getResponse3(), left.getResponse4()));
        Set<String> rightAnswers = new HashSet<>(Arrays.asList(
                right.getResponse1(), right.getResponse2(), right.getResponse3(), right.getResponse4()));
        leftAnswers.remove(null);
        rightAnswers.remove(null);
        return leftAnswers.size() == ANSWER_COUNT
                && rightAnswers.size() == ANSWER_COUNT
                && leftAnswers.equals(rightAnswers);
    }

    private boolean areTrueFalseAnswersExactlyDuplicate(Question left, Question right) {
        String leftAnswer = left.getResponse1();
        String rightAnswer = right.getResponse1();
        return leftAnswer != null && !leftAnswer.isBlank()
                && rightAnswer != null && !rightAnswer.isBlank()
                && leftAnswer.equals(rightAnswer);
    }
}
