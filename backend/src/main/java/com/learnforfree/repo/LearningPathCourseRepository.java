package com.learnforfree.repo;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import com.learnforfree.domain.LearningPathCourse;

public interface LearningPathCourseRepository extends JpaRepository<LearningPathCourse, LearningPathCourse.Key> {

    List<LearningPathCourse> findByPathIdOrderByPositionAsc(UUID pathId);

    List<LearningPathCourse> findBySkillIdIn(Collection<UUID> skillIds);

    @Transactional
    long deleteByPathId(UUID pathId);
}
