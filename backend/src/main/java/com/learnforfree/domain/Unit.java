package com.learnforfree.domain;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A chapter inside a skill, e.g. "Variables and Types". Contains ordered lessons. */
@Entity
@Table(name = "units")
public class Unit {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "skill_id", nullable = false, updatable = false)
    private UUID skillId;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String summary = "";

    @Column(nullable = false)
    private int position;

    protected Unit() {
    }

    public Unit(UUID skillId) {
        this.skillId = skillId;
    }

    public UUID getId() { return id; }
    public UUID getSkillId() { return skillId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public int getPosition() { return position; }
    public void setPosition(int position) { this.position = position; }
}
