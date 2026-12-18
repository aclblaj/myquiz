package com.unitbv.myquiz.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Compact question-bank option used in filter and selection lists. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuestionBankOptionDto {
    private Long id;
    private String name;
    private String course;
}

