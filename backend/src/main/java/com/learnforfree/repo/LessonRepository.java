package com.learnforfree.repo;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.learnforfree.domain.Lesson;

public interface LessonRepository extends JpaRepository<Lesson, UUID> {

    List<Lesson> findByUnitIdOrderByPositionAsc(UUID unitId);

    List<Lesson> findByUnitIdInOrderByPositionAsc(Collection<UUID> unitIds);

    @Query("select coalesce(max(l.position), -1) from Lesson l where l.unitId = ?1")
    int maxPosition(UUID unitId);
}
