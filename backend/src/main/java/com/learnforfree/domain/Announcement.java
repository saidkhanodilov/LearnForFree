package com.learnforfree.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A message from the admin team, shown in the app and sent as a push notification. */
@Entity
@Table(name = "announcements")
public class Announcement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String body;

    @Column(nullable = false)
    private String link = "";

    /** all, students or teachers. */
    @Column(nullable = false)
    private String audience;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Announcement() {
    }

    public Announcement(String title, String body, String link, String audience, UUID createdBy) {
        this.title = title;
        this.body = body;
        this.link = link;
        this.audience = audience;
        this.createdBy = createdBy;
    }

    public UUID getId() { return id; }
    public String getTitle() { return title; }
    public String getBody() { return body; }
    public String getLink() { return link; }
    public String getAudience() { return audience; }
    public Instant getCreatedAt() { return createdAt; }
}
