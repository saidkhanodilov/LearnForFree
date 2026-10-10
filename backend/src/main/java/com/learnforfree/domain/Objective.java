package com.learnforfree.domain;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Something a learner should know by the end of a course, e.g. "Explain what a primitive type is". */
@Entity
@Table(name = "objectives")
public class Objective {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "skill_id", nullable = false, updatable = false)
    private UUID skillId;

    @Column(nullable = false)
    private String text;

    @Column(nullable = false)
    private int position;

    protected Objective() {
    }

    public Objective(UUID skillId, String text, int position) {
        this.skillId = skillId;
        this.text = text;
        this.position = position;
    }

    public UUID getId() { return id; }
    public UUID getSkillId() { return skillId; }
    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
    public int getPosition() { return position; }
    public void setPosition(int position) { this.position = position; }
}
