package com.learnforfree.repo;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.learnforfree.domain.LessonProgress;

public interface LessonProgressRepository extends JpaRepository<LessonProgress, LessonProgress.Key> {

    List<LessonProgress> findByUserIdOrderByCompletedAtDesc(UUID userId);

    /** Everyone's completions for the given lessons (teacher class reports). */
    List<LessonProgress> findByLessonIdIn(Collection<UUID> lessonIds);

    /** True if this learner completed something at or after the given instant (used for "today"). */
    boolean existsByUserIdAndCompletedAtGreaterThanEqual(UUID userId, Instant since);

    /** Rows of [userId, completedCount] for the given learners (admin learner list, one page at a time). */
    @Query("select p.userId, count(p) from LessonProgress p where p.userId in ?1 group by p.userId")
    List<Object[]> countForUsers(Collection<UUID> userIds);

    @Query("select count(distinct p.userId) from LessonProgress p where p.completedAt >= ?1")
    long countActiveUsersSince(Instant since);

    /** Rows of [day (java.sql.Date), completions] in UTC days, from the given instant onwards. */
    @Query(value = "select cast(date_trunc('day', completed_at at time zone 'UTC') as date) as day, count(*) "
            + "from lff.lesson_progress where completed_at >= :since group by day order by day",
            nativeQuery = true)
    List<Object[]> countCompletionsPerDaySince(@Param("since") Instant since);
}
