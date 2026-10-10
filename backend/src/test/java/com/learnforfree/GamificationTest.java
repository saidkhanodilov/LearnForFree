package com.learnforfree;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.learnforfree.service.Gamification;

class GamificationTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 10);

    @Test
    void streakCountsConsecutiveDaysBackFromToday() {
        Set<LocalDate> days = Set.of(TODAY, TODAY.minusDays(1), TODAY.minusDays(2));
        assertThat(Gamification.streak(days, TODAY)).isEqualTo(3);
    }

    @Test
    void streakStaysAliveUntilTheDayEndsEvenBeforeTodaysLesson() {
        // Nothing yet today: the streak counts from yesterday rather than resetting at midnight.
        Set<LocalDate> days = Set.of(TODAY.minusDays(1), TODAY.minusDays(2));
        assertThat(Gamification.streak(days, TODAY)).isEqualTo(2);
    }

    @Test
    void aMissedDayBreaksTheStreak() {
        Set<LocalDate> days = Set.of(TODAY, TODAY.minusDays(2), TODAY.minusDays(3));
        assertThat(Gamification.streak(days, TODAY)).isEqualTo(1);
    }

    @Test
    void noActivityMeansNoStreak() {
        assertThat(Gamification.streak(Set.of(), TODAY)).isZero();
        assertThat(Gamification.streak(Set.of(TODAY.minusDays(5)), TODAY)).isZero();
    }

    @Test
    void xpCountsLessonsAndPassedQuizzes() {
        assertThat(Gamification.xp(3, 2)).isEqualTo(3 * Gamification.XP_PER_LESSON + 2 * Gamification.XP_PER_PASSED_QUIZ);
        assertThat(Gamification.xp(0, 0)).isZero();
    }
}
