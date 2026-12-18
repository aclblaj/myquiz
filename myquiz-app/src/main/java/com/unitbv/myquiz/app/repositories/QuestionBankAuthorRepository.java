package com.unitbv.myquiz.app.repositories;

import com.unitbv.myquiz.app.entities.QuestionBankAuthor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repository interface for QuestionBankAuthor entity operations.
 * Uses Specification pattern.
 */
@Repository
public interface QuestionBankAuthorRepository extends JpaRepository<QuestionBankAuthor, Long>, JpaSpecificationExecutor<QuestionBankAuthor> {

    List<QuestionBankAuthor> findAllByAuthor_IdIn(Collection<Long> authorIds);

    boolean existsByAuthor_Id(Long authorId);

}

