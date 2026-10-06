package com.learnforfree.repo;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.learnforfree.domain.QuizQuestion;

public interface QuizQuestionRepository extends JpaRepository<QuizQuestion, UUID> {

    List<QuizQuestion> findByUnitIdOrderByPositionAsc(UUID unitId);

    List<QuizQuestion> findByUnitIdInOrderByPositionAsc(Collection<UUID> unitIds);

    /** Rows of [unitId, questionCount]. */
    @Query("select q.unitId, count(q) from QuizQuestion q where q.unitId in ?1 group by q.unitId")
    List<Object[]> countPerUnit(Collection<UUID> unitIds);

    @Query("select coalesce(max(q.position), -1) from QuizQuestion q where q.unitId = ?1")
    int maxPosition(UUID unitId);
}
