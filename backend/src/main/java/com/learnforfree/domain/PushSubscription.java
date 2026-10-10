package com.learnforfree.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One browser or device that accepted notifications. The endpoint is the push service's address for it. */
@Entity
@Table(name = "push_subscriptions")
public class PushSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, unique = true)
    private String endpoint;

    @Column(name = "p256dh", nullable = false)
    private String p256dh;

    @Column(name = "auth_secret", nullable = false)
    private String authSecret;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected PushSubscription() {
    }

    public PushSubscription(UUID userId, String endpoint, String p256dh, String authSecret) {
        this.userId = userId;
        this.endpoint = endpoint;
        this.p256dh = p256dh;
        this.authSecret = authSecret;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getEndpoint() { return endpoint; }
    public String getP256dh() { return p256dh; }
    public String getAuthSecret() { return authSecret; }
    public Instant getCreatedAt() { return createdAt; }

    /** Used when a device signs in as someone else: the endpoint now belongs to that learner. */
    public void reassignTo(UUID newUserId, String newP256dh, String newAuthSecret) {
        this.userId = newUserId;
        this.p256dh = newP256dh;
        this.authSecret = newAuthSecret;
    }
}
