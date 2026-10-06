package com.learnforfree.repo;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.learnforfree.domain.LessonProgress;

public interface LessonProgressRepository extends JpaRepository<LessonProgress, LessonProgress.Key> {

    List<LessonProgress> findByUserIdOrderByCompletedAtDesc(UUID userId);

    /** Rows of [userId, completedCount] for the admin user list. */
    @Query("select p.userId, count(p) from LessonProgress p group by p.userId")
    List<Object[]> countPerUser();
}
