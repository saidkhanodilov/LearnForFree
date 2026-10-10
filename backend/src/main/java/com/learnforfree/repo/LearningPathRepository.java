package com.learnforfree.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.learnforfree.domain.LearningPath;

public interface LearningPathRepository extends JpaRepository<LearningPath, UUID> {

    Optional<LearningPath> findBySlug(String slug);

    boolean existsBySlug(String slug);

    List<LearningPath> findAllByPublishedTrueOrderByPositionAscCreatedAtAsc();

    List<LearningPath> findAllByOrderByPositionAscCreatedAtAsc();

    List<LearningPath> findAllByOwnerIdOrderByPositionAscCreatedAtAsc(UUID ownerId);

    @Query("select coalesce(max(p.position), -1) from LearningPath p")
    int maxPosition();
}
