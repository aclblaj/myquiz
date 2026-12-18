package com.unitbv.myquiz.app.mapper;

import com.unitbv.myquiz.api.dto.DuplicateRecomputeHistoryDto;
import com.unitbv.myquiz.app.entities.DuplicateRecomputeHistory;
import org.springframework.stereotype.Component;

@Component
public class DuplicateRecomputeHistoryMapper {

    public DuplicateRecomputeHistoryDto toDto(DuplicateRecomputeHistory entity) {
        if (entity == null) {
            return null;
        }

        DuplicateRecomputeHistoryDto dto = new DuplicateRecomputeHistoryDto();
        dto.setId(entity.getId());
        dto.setCourseId(entity.getCourseId());
        dto.setCourseName(entity.getCourseName());
        dto.setQuestionBankId(entity.getQuestionBankId());
        dto.setAuthorId(entity.getAuthorId());
        dto.setStrategy(entity.getStrategy());
        dto.setTotalQuestions(entity.getTotalQuestions());
        dto.setMultichoiceQuestions(entity.getMultichoiceQuestions());
        dto.setTruefalseQuestions(entity.getTruefalseQuestions());
        dto.setDuplicateLinksRemoved(entity.getDuplicateLinksRemoved());
        dto.setDuplicateErrorsRemoved(entity.getDuplicateErrorsRemoved());
        dto.setDuplicateErrorsCreated(entity.getDuplicateErrorsCreated());
        dto.setStartedAt(entity.getStartedAt());
        dto.setEndedAt(entity.getEndedAt());
        dto.setDurationMs(entity.getDurationMs());
        dto.setSavedAt(entity.getSavedAt());
        return dto;
    }
}
