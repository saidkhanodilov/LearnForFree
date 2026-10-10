package com.learnforfree.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/**
 * One learning step. A VIDEO lesson plays an uploaded file or an embedded
 * YouTube/Vimeo video, an ARTICLE renders Markdown, and RESOURCES is mainly a
 * list of downloads. Every kind may carry Markdown notes and attachments.
 */
@Entity
@Table(name = "lessons")
@EntityListeners(CatalogChangeListener.class)
public class Lesson {

    public enum Kind { VIDEO, ARTICLE, RESOURCES }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "unit_id", nullable = false, updatable = false)
    private UUID unitId;

    @Column(nullable = false)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Kind kind;

    @Column(nullable = false)
    private String body = "";

    @Column(name = "video_storage_path")
    private String videoStoragePath;

    @Column(name = "video_mime")
    private String videoMime;

    /** Normalised embed URL (youtube-nocookie / player.vimeo). */
    @Column(name = "video_url")
    private String videoUrl;

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @Column(nullable = false)
    private int position;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected Lesson() {
    }

    public Lesson(UUID unitId) {
        this.unitId = unitId;
    }

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUnitId() { return unitId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Kind getKind() { return kind; }
    public void setKind(Kind kind) { this.kind = kind; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public String getVideoStoragePath() { return videoStoragePath; }
    public void setVideoStoragePath(String videoStoragePath) { this.videoStoragePath = videoStoragePath; }
    public String getVideoMime() { return videoMime; }
    public void setVideoMime(String videoMime) { this.videoMime = videoMime; }
    public String getVideoUrl() { return videoUrl; }
    public void setVideoUrl(String videoUrl) { this.videoUrl = videoUrl; }
    public Integer getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(Integer durationSeconds) { this.durationSeconds = durationSeconds; }
    public int getPosition() { return position; }
    public void setPosition(int position) { this.position = position; }
    public Instant getUpdatedAt() { return updatedAt; }
}
