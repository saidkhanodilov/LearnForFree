package com.learnforfree.domain;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** One course inside a learning path, at a given position. */
@Entity
@Table(name = "learning_path_courses")
@IdClass(LearningPathCourse.Key.class)
public class LearningPathCourse {

    @Id
    @Column(name = "path_id")
    private UUID pathId;

    @Id
    @Column(name = "skill_id")
    private UUID skillId;

    @Column(nullable = false)
    private int position;

    protected LearningPathCourse() {
    }

    public LearningPathCourse(UUID pathId, UUID skillId, int position) {
        this.pathId = pathId;
        this.skillId = skillId;
        this.position = position;
    }

    public UUID getPathId() { return pathId; }
    public UUID getSkillId() { return skillId; }
    public int getPosition() { return position; }

    public static class Key implements Serializable {
        private UUID pathId;
        private UUID skillId;

        public Key() {
        }

        public Key(UUID pathId, UUID skillId) {
            this.pathId = pathId;
            this.skillId = skillId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(pathId, k.pathId) && Objects.equals(skillId, k.skillId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(pathId, skillId);
        }
    }
}
