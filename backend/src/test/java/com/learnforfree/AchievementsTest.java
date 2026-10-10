package com.learnforfree;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.learnforfree.service.Achievements;

class AchievementsTest {

    private static final UUID OBJ_A = UUID.randomUUID();
    private static final UUID OBJ_B = UUID.randomUUID();
    private static final UUID OBJ_UNTAUGHT = UUID.randomUUID();
    private static final UUID LESSON_1 = UUID.randomUUID();
    private static final UUID LESSON_2 = UUID.randomUUID();

    @Test
    void anObjectiveIsAchievedOnlyWhenEveryLessonTeachingItIsCompleted() {
        Map<UUID, Set<UUID>> teaching = Map.of(
                OBJ_A, Set.of(LESSON_1, LESSON_2),
                OBJ_B, Set.of(LESSON_2),
                OBJ_UNTAUGHT, Set.of());

        assertThat(Achievements.achieved(teaching, Set.of(LESSON_1))).isEmpty();
        assertThat(Achievements.achieved(teaching, Set.of(LESSON_2))).containsExactly(OBJ_B);
        assertThat(Achievements.achieved(teaching, Set.of(LESSON_1, LESSON_2)))
                .containsExactlyInAnyOrder(OBJ_A, OBJ_B);
    }

    @Test
    void anObjectiveWithNoLessonsCanNeverBeAchieved() {
        Map<UUID, Set<UUID>> teaching = Map.of(OBJ_UNTAUGHT, Set.of());
        assertThat(Achievements.achieved(teaching, Set.of(LESSON_1, LESSON_2))).isEmpty();
    }

    @Test
    void percentRoundsAndHandlesEmptyCourses() {
        assertThat(Achievements.percent(0, 0)).isZero();
        assertThat(Achievements.percent(1, 3)).isEqualTo(33);
        assertThat(Achievements.percent(2, 3)).isEqualTo(67);
        assertThat(Achievements.percent(3, 3)).isEqualTo(100);
    }
}
