package com.learnforfree.domain;

import java.time.Instant;
import java.time.LocalDate;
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
    public static final String ROLE_TEACHER = "teacher";
    public static final String ROLE_ADMIN = "admin";
    public static final int DEFAULT_REMINDER_HOUR = 19;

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

    /** IANA zone name reported by the learner's browser, e.g. "Asia/Tashkent". */
    @Column(name = "time_zone", nullable = false)
    private String timeZone = "UTC";

    /** Local hour (0-23) at which the daily reminder is due. */
    @Column(name = "reminder_hour", nullable = false)
    private int reminderHour = DEFAULT_REMINDER_HOUR;

    @Column(name = "reminders_enabled", nullable = false)
    private boolean remindersEnabled;

    @Column(name = "last_reminded_on")
    private LocalDate lastRemindedOn;

    /** When the learner last opened the announcements list. Anything newer is unread. */
    @Column(name = "last_seen_announcements_at", nullable = false)
    private Instant lastSeenAnnouncementsAt = Instant.now();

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

    public boolean isTeacher() {
        return ROLE_TEACHER.equals(role);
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
    public String getTimeZone() { return timeZone; }
    public void setTimeZone(String timeZone) { this.timeZone = timeZone; }
    public int getReminderHour() { return reminderHour; }
    public void setReminderHour(int reminderHour) { this.reminderHour = reminderHour; }
    public boolean isRemindersEnabled() { return remindersEnabled; }
    public void setRemindersEnabled(boolean remindersEnabled) { this.remindersEnabled = remindersEnabled; }
    public LocalDate getLastRemindedOn() { return lastRemindedOn; }
    public Instant getLastSeenAnnouncementsAt() { return lastSeenAnnouncementsAt; }
    public void setLastSeenAnnouncementsAt(Instant at) { this.lastSeenAnnouncementsAt = at; }
    public void setLastRemindedOn(LocalDate lastRemindedOn) { this.lastRemindedOn = lastRemindedOn; }
}
