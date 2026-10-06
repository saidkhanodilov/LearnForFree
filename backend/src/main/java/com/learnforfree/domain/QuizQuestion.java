package com.learnforfree.domain;

import java.util.List;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One multiple-choice question in a unit quiz. Exactly one option is correct. */
@Entity
@Table(name = "quiz_questions")
public class QuizQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "unit_id", nullable = false, updatable = false)
    private UUID unitId;

    @Column(nullable = false)
    private String prompt;

    @Convert(converter = StringListConverter.class)
    @Column(name = "options_json", nullable = false)
    private List<String> options;

    @Column(name = "correct_index", nullable = false)
    private int correctIndex;

    @Column(nullable = false)
    private String explanation = "";

    @Column(nullable = false)
    private int position;

    protected QuizQuestion() {
    }

    public QuizQuestion(UUID unitId) {
        this.unitId = unitId;
    }

    public UUID getId() { return id; }
    public UUID getUnitId() { return unitId; }
    public String getPrompt() { return prompt; }
    public void setPrompt(String prompt) { this.prompt = prompt; }
    public List<String> getOptions() { return options; }
    public void setOptions(List<String> options) { this.options = List.copyOf(options); }
    public int getCorrectIndex() { return correctIndex; }
    public void setCorrectIndex(int correctIndex) { this.correctIndex = correctIndex; }
    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }
    public int getPosition() { return position; }
    public void setPosition(int position) { this.position = position; }
}
