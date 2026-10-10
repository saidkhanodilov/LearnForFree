package com.learnforfree.repo;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.learnforfree.domain.QuizAttempt;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, UUID> {

    List<QuizAttempt> findByUserId(UUID userId);

    List<QuizAttempt> findByUserIdAndUnitIdOrderByCreatedAtDesc(UUID userId, UUID unitId);

    long countByPassedTrue();
}
