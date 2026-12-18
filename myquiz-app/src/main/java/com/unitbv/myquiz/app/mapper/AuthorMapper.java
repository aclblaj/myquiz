package com.unitbv.myquiz.app.mapper;

import com.unitbv.myquiz.api.dto.AuthorDto;
import com.unitbv.myquiz.api.dto.AuthorSummaryDto;
import com.unitbv.myquiz.app.entities.Author;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface AuthorMapper {

    AuthorDto toDto(Author author);

    AuthorSummaryDto toSummaryDto(Author author);

    AuthorSummaryDto toSummaryDto(AuthorDto author);
}
