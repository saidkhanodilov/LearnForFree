package com.learnforfree.repo;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import com.learnforfree.domain.LessonObjective;

public interface LessonObjectiveRepository extends JpaRepository<LessonObjective, LessonObjective.Key> {

    List<LessonObjective> findByLessonIdIn(Collection<UUID> lessonIds);

    @Transactional
    long deleteByLessonId(UUID lessonId);

    @Transactional
    long deleteByObjectiveId(UUID objectiveId);
}
