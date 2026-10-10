package com.learnforfree.domain;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** Tags a lesson with an objective it teaches. The composite key is (lesson, objective). */
@Entity
@Table(name = "lesson_objectives")
@IdClass(LessonObjective.Key.class)
public class LessonObjective {

    @Id
    @Column(name = "lesson_id")
    private UUID lessonId;

    @Id
    @Column(name = "objective_id")
    private UUID objectiveId;

    protected LessonObjective() {
    }

    public LessonObjective(UUID lessonId, UUID objectiveId) {
        this.lessonId = lessonId;
        this.objectiveId = objectiveId;
    }

    public UUID getLessonId() { return lessonId; }
    public UUID getObjectiveId() { return objectiveId; }

    /** The composite primary key, as JPA requires for @IdClass. */
    public static class Key implements Serializable {
        private UUID lessonId;
        private UUID objectiveId;

        public Key() {
        }

        public Key(UUID lessonId, UUID objectiveId) {
            this.lessonId = lessonId;
            this.objectiveId = objectiveId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(lessonId, k.lessonId) && Objects.equals(objectiveId, k.objectiveId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(lessonId, objectiveId);
        }
    }
}
