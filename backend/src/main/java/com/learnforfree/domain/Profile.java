package com.learnforfree.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A learner or admin. The id is the Supabase Auth user id (JWT "sub"). */
@Entity
@Table(name = "profiles")
public class Profile {

    public static final String ROLE_STUDENT = "student";
    public static final String ROLE_ADMIN = "admin";

    @Id
    private UUID id;

    @Column(nullable = false)
    private String email;

    @Column(name = "full_name", nullable = false)
    private String fullName = "";

    @Column(nullable = false)
    private String role = ROLE_STUDENT;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt = Instant.now();

    protected Profile() {
    }

    public Profile(UUID id, String email, String fullName) {
        this.id = id;
        this.email = email;
        this.fullName = fullName == null ? "" : fullName;
    }

    public boolean isAdmin() {
        return ROLE_ADMIN.equals(role);
    }

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(Instant lastSeenAt) { this.lastSeenAt = lastSeenAt; }
}
