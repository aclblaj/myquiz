package com.unitbv.myquiz.app.services.duplicate;

import com.unitbv.myquiz.api.dto.CourseDuplicateRecomputeResultDto;
import com.unitbv.myquiz.api.dto.DuplicateRecomputeHistoryDto;
import com.unitbv.myquiz.app.entities.DuplicateRecomputeHistory;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.mapper.DuplicateRecomputeHistoryMapper;
import com.unitbv.myquiz.app.repositories.DuplicateRecomputeHistoryRepository;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class DuplicateRecomputeHistoryService {

    private static final Logger log = LoggerFactory.getLogger(DuplicateRecomputeHistoryService.class);

    private final DuplicateRecomputeHistoryRepository historyRepository;
    private final DuplicateRecomputeHistoryMapper historyMapper;

    public DuplicateRecomputeHistoryService(
            DuplicateRecomputeHistoryRepository historyRepository,
            DuplicateRecomputeHistoryMapper historyMapper) {
        this.historyRepository = historyRepository;
        this.historyMapper = historyMapper;
    }

    @Transactional
    public DuplicateRecomputeHistoryDto saveRecomputeHistory(
            CourseDuplicateRecomputeResultDto result,
            String strategy,
            Long courseId,
            Long questionBankId,
            Long authorId) {
        if (result == null) {
            throw new InvalidRequestException("Recompute result cannot be null");
        }

        DuplicateRecomputeHistory entity = new DuplicateRecomputeHistory();
        entity.setCourseId(result.getCourseId() != null ? result.getCourseId() : courseId);
        entity.setCourseName(result.getCourseName());
        entity.setQuestionBankId(questionBankId);
        entity.setAuthorId(authorId);
        entity.setStrategy(strategy);
        entity.setTotalQuestions(result.getTotalQuestions());
        entity.setMultichoiceQuestions(result.getMultichoiceQuestions());
        entity.setTruefalseQuestions(result.getTruefalseQuestions());
        entity.setDuplicateLinksRemoved(result.getDuplicateLinksRemoved());
        entity.setDuplicateErrorsRemoved(result.getDuplicateErrorsRemoved());
        entity.setDuplicateErrorsCreated(result.getDuplicateErrorsCreated());
        entity.setStartedAt(result.getStartedAt());
        entity.setEndedAt(result.getEndedAt());
        entity.setDurationMs(result.getDurationMs());

        return historyMapper.toDto(historyRepository.save(entity));
    }

    @Transactional
    public DuplicateRecomputeHistoryDto saveExactDuplicateDeletionHistory(
            Long courseId,
            String courseName,
            int totalQuestions,
            int deletedCount,
            OffsetDateTime startedAt,
            OffsetDateTime endedAt,
            long durationMs) {
        DuplicateRecomputeHistory entity = new DuplicateRecomputeHistory();
        entity.setCourseId(courseId);
        entity.setCourseName(courseName);
        entity.setStrategy("DELETE_EXACT_DUPLICATES");
        entity.setTotalQuestions(totalQuestions);
        entity.setDuplicateLinksRemoved(deletedCount);
        entity.setStartedAt(startedAt);
        entity.setEndedAt(endedAt);
        entity.setDurationMs(durationMs);
        DuplicateRecomputeHistory saved = historyRepository.save(entity);
        log.atInfo().addArgument(saved.getId()).addArgument(courseName)
                .log("Saved delete-exact-duplicates history entry id={} for course '{}'");
        return historyMapper.toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<DuplicateRecomputeHistoryDto> getRecomputeHistory() {
        return historyRepository.findAllByOrderBySavedAtDesc().stream()
                .map(historyMapper::toDto)
                .toList();
    }

    @Transactional
    public void deleteRecomputeHistoryEntry(Long id) {
        if (id == null) {
            throw new InvalidRequestException("History entry ID cannot be null");
        }
        if (!historyRepository.existsById(id)) {
            throw new ResourceNotFoundException(
                    ApiErrorCode.RESOURCE_NOT_FOUND, "History entry not found with ID: " + id);
        }
        historyRepository.deleteById(id);
    }
}
