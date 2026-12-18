package com.unitbv.myquiz.app.services.duplicate;

import com.unitbv.myquiz.app.entities.Question;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Builds and combines the human-readable explanations attached to duplicate matches. */
@Component
public class DuplicateCauseFormatter {

    private static final int MAX_LENGTH = 1000;
    private static final String DEFAULT_DUPLICATE = "Duplicate detected";
    private static final String DEFAULT_SUFFIX = "duplicate detected";
    private static final String FIELD_TITLE = "Title";
    private static final String FIELD_TEXT = "Text";
    private static final String FIELD_ANSWER = "Answer";
    private static final String SUBSTRING_TEMPLATE = "%s: '%s' found as substring into '%s'";
    private static final String EXACT_TEMPLATE = "%s: '%s' matches exactly '%s'";
    private static final String SIMILAR_TEMPLATE = "%s: '%s' considered similar to '%s'";
    private static final String PART_DELIMITER = "; ";
    private static final String PART_SPLIT_REGEX = "\\s*;\\s*";
    private static final int PRIORITY_EXACT = 0;
    private static final int PRIORITY_SUBSTRING = 1;
    private static final int PRIORITY_SIMILAR = 2;
    private static final int PRIORITY_GENERIC = 3;

    public String buildMultichoiceDuplicateCause(
            Question source,
            Question candidate,
            boolean titleMatch,
            boolean answerMatch,
            AbstractQuestionSimilarityStrategy similarityStrategy) {
        List<String> causes = new ArrayList<>(2);
        if (titleMatch) {
            causes.add(buildFieldDuplicateCause(
                    FIELD_TITLE, source.getTitle(), candidate.getTitle(), similarityStrategy));
        }
        if (answerMatch) {
            causes.add(buildMultichoiceAnswerCause(source, candidate, similarityStrategy));
        }
        return mergeCauseParts(causes);
    }

    public String buildTrueFalseDuplicateCause(
            Question source,
            Question candidate,
            boolean titleMatch,
            boolean textMatch,
            AbstractQuestionSimilarityStrategy similarityStrategy) {
        List<String> causes = new ArrayList<>(2);
        if (titleMatch) {
            causes.add(buildFieldDuplicateCause(
                    FIELD_TITLE, source.getTitle(), candidate.getTitle(), similarityStrategy));
        }
        if (textMatch) {
            causes.add(buildFieldDuplicateCause(
                    FIELD_TEXT, source.getText(), candidate.getText(), similarityStrategy));
        }
        return mergeCauseParts(causes);
    }

    public String sanitizeOrDefault(String cause) {
        if (cause == null || cause.isBlank()) {
            return DEFAULT_DUPLICATE;
        }
        return sanitize(cause);
    }

    public String mergeDuplicateCauses(String existing, String incoming) {
        if (existing == null || existing.isBlank()) {
            return sanitize(incoming);
        }
        if (incoming == null || incoming.isBlank()) {
            return sanitize(existing);
        }

        Set<String> parts = new LinkedHashSet<>();
        addCauseParts(parts, existing);
        addCauseParts(parts, incoming);
        String merged = parts.stream()
                .sorted(this::compareCauseParts)
                .collect(Collectors.joining(PART_DELIMITER));
        return sanitize(merged);
    }

    private String buildMultichoiceAnswerCause(
            Question source,
            Question candidate,
            AbstractQuestionSimilarityStrategy similarityStrategy) {
        List<String> sourceAnswers = Arrays.asList(
                source.getResponse1(), source.getResponse2(), source.getResponse3(), source.getResponse4());
        List<String> candidateAnswers = Arrays.asList(
                candidate.getResponse1(), candidate.getResponse2(), candidate.getResponse3(), candidate.getResponse4());

        for (String sourceAnswer : sourceAnswers) {
            String normalizedSource = normalize(sourceAnswer);
            if (normalizedSource == null) {
                continue;
            }
            for (String candidateAnswer : candidateAnswers) {
                String normalizedCandidate = normalize(candidateAnswer);
                if (normalizedCandidate == null) {
                    continue;
                }
                if (isSubstringMatch(normalizedSource, normalizedCandidate)) {
                    return buildSubstringCause(FIELD_ANSWER, sourceAnswer, candidateAnswer);
                }
                if (similarityStrategy != null
                        && similarityStrategy.isSimilar(normalizedSource, normalizedCandidate)) {
                    return buildSimilarityCause(FIELD_ANSWER, sourceAnswer, candidateAnswer);
                }
            }
        }
        return FIELD_ANSWER + " " + DEFAULT_SUFFIX;
    }

    private String buildFieldDuplicateCause(
            String fieldName,
            String sourceValue,
            String candidateValue,
            AbstractQuestionSimilarityStrategy similarityStrategy) {
        String normalizedSource = normalize(sourceValue);
        String normalizedCandidate = normalize(candidateValue);
        if (normalizedSource == null || normalizedCandidate == null) {
            return fieldName + " " + DEFAULT_SUFFIX;
        }
        if (isSubstringMatch(normalizedSource, normalizedCandidate)) {
            return buildSubstringCause(fieldName, sourceValue, candidateValue);
        }
        if (similarityStrategy != null
                && similarityStrategy.isSimilar(normalizedSource, normalizedCandidate)) {
            return buildSimilarityCause(fieldName, sourceValue, candidateValue);
        }
        return fieldName + " " + DEFAULT_SUFFIX;
    }

    private String buildSubstringCause(String fieldName, String sourceValue, String candidateValue) {
        String source = safeCauseValue(sourceValue);
        String candidate = safeCauseValue(candidateValue);
        String normalizedSource = normalize(source);
        String normalizedCandidate = normalize(candidate);
        if (normalizedSource == null || normalizedCandidate == null) {
            return fieldName + ": " + DEFAULT_SUFFIX;
        }
        if (normalizedSource.contains(normalizedCandidate) && !normalizedSource.equals(normalizedCandidate)) {
            return SUBSTRING_TEMPLATE.formatted(fieldName, candidate, source);
        }
        if (normalizedCandidate.contains(normalizedSource) && !normalizedSource.equals(normalizedCandidate)) {
            return SUBSTRING_TEMPLATE.formatted(fieldName, source, candidate);
        }
        return EXACT_TEMPLATE.formatted(fieldName, source, candidate);
    }

    private String buildSimilarityCause(String fieldName, String sourceValue, String candidateValue) {
        return SIMILAR_TEMPLATE.formatted(fieldName,
                safeCauseValue(sourceValue), safeCauseValue(candidateValue));
    }

    private String safeCauseValue(String value) {
        return value == null ? "" : value.trim();
    }

    private String mergeCauseParts(List<String> causeParts) {
        if (causeParts == null || causeParts.isEmpty()) {
            return DEFAULT_DUPLICATE;
        }
        return causeParts.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(part -> !part.isEmpty())
                .distinct()
                .sorted(this::compareCauseParts)
                .collect(Collectors.joining(PART_DELIMITER));
    }

    private void addCauseParts(Set<String> parts, String cause) {
        if (parts == null || cause == null || cause.isBlank()) {
            return;
        }
        for (String part : cause.split(PART_SPLIT_REGEX)) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                parts.add(trimmed);
            }
        }
    }

    private int compareCauseParts(String left, String right) {
        int leftPriority = causePriority(left);
        int rightPriority = causePriority(right);
        if (leftPriority != rightPriority) {
            return Integer.compare(leftPriority, rightPriority);
        }
        String safeLeft = left == null ? "" : left;
        String safeRight = right == null ? "" : right;
        return safeLeft.compareToIgnoreCase(safeRight);
    }

    private int causePriority(String causePart) {
        if (causePart == null || causePart.isBlank()) {
            return PRIORITY_GENERIC;
        }
        String normalized = causePart.toLowerCase(Locale.ROOT);
        if (normalized.contains("matches exactly")) {
            return PRIORITY_EXACT;
        }
        if (normalized.contains("found as substring")) {
            return PRIORITY_SUBSTRING;
        }
        if (normalized.contains("considered similar")) {
            return PRIORITY_SIMILAR;
        }
        return PRIORITY_GENERIC;
    }

    private String sanitize(String cause) {
        if (cause == null) {
            return null;
        }
        String trimmed = cause.trim();
        return trimmed.length() <= MAX_LENGTH ? trimmed : trimmed.substring(0, MAX_LENGTH);
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isSubstringMatch(String left, String right) {
        return left != null && right != null && (left.contains(right) || right.contains(left));
    }
}
