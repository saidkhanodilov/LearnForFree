package com.learnforfree.service;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The pure rules behind learning objectives and learning paths. They use no Spring and no database, so the
 * tests can check them directly and they behave the same wherever they are called.
 */
public final class Achievements {

    private Achievements() {
    }

    /**
     * Objectives a learner has achieved. An objective counts once every lesson tagged with it is completed.
     * An objective with no lessons tagged yet cannot be achieved, because nothing teaches it yet.
     *
     * @param lessonsByObjective objective id to the ids of the lessons that teach it
     * @param completedLessons   the learner's completed lesson ids
     */
    public static Set<UUID> achieved(Map<UUID, Set<UUID>> lessonsByObjective, Set<UUID> completedLessons) {
        Set<UUID> out = new HashSet<>();
        for (Map.Entry<UUID, Set<UUID>> entry : lessonsByObjective.entrySet()) {
            Set<UUID> required = entry.getValue();
            if (!required.isEmpty() && completedLessons.containsAll(required)) {
                out.add(entry.getKey());
            }
        }
        return out;
    }

    /** A whole-number percentage, rounded. Zero when there is nothing to do yet. */
    public static int percent(int done, int total) {
        return total <= 0 ? 0 : (int) Math.round(done * 100.0 / total);
    }
}
