package com.learnforfree.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One submission of a unit quiz by a learner. Every attempt is kept. */
@Entity
@Table(name = "quiz_attempts")
public class QuizAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "unit_id", nullable = false, updatable = false)
    private UUID unitId;

    @Column(nullable = false)
    private int score;

    @Column(nullable = false)
    private int total;

    @Column(nullable = false)
    private boolean passed;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected QuizAttempt() {
    }

    public QuizAttempt(UUID userId, UUID unitId, int score, int total, boolean passed) {
        this.userId = userId;
        this.unitId = unitId;
        this.score = score;
        this.total = total;
        this.passed = passed;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getUnitId() { return unitId; }
    public int getScore() { return score; }
    public int getTotal() { return total; }
    public boolean isPassed() { return passed; }
    public Instant getCreatedAt() { return createdAt; }

    /** Score as a whole percentage. */
    public int percent() {
        return total == 0 ? 0 : Math.round(score * 100f / total);
    }
}
