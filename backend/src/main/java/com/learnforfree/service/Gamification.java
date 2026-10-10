package com.learnforfree.service;

import java.time.LocalDate;
import java.util.Set;

/**
 * The game layer: streaks, XP and the daily goal. Everything is derived from
 * what learners already do (completed lessons and passed quizzes), so it needs
 * no extra storage and cannot drift out of step with the progress records.
 */
public final class Gamification {

    public static final int XP_PER_LESSON = 10;
    public static final int XP_PER_PASSED_QUIZ = 30;
    /** Lessons a learner should finish each day to keep the streak comfortable. */
    public static final int DAILY_GOAL = 1;

    private Gamification() {
    }

    /**
     * Consecutive days with activity, counting back from today. If nothing has
     * happened yet today, the streak is still alive (it counts back from yesterday)
     * until the day ends.
     */
    public static int streak(Set<LocalDate> activeDays, LocalDate today) {
        LocalDate day = activeDays.contains(today) ? today : today.minusDays(1);
        int count = 0;
        while (activeDays.contains(day)) {
            count++;
            day = day.minusDays(1);
        }
        return count;
    }

    /** XP earned so far: 10 per lesson, plus 30 per unit quiz passed. */
    public static int xp(int lessonsCompleted, int passedQuizzes) {
        return lessonsCompleted * XP_PER_LESSON + passedQuizzes * XP_PER_PASSED_QUIZ;
    }
}
