package com.unitbv.myquiz.app.repositories;

import com.unitbv.myquiz.app.entities.DuplicateDeletionJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DuplicateDeletionJobRepository extends JpaRepository<DuplicateDeletionJob, UUID> {
    Optional<DuplicateDeletionJob> findFirstByCourseIdOrderByCreatedAtDesc(Long courseId);
    boolean existsByCourseIdAndStatusIn(Long courseId, List<String> statuses);
    List<DuplicateDeletionJob> findByStatusIn(List<String> statuses);
}
