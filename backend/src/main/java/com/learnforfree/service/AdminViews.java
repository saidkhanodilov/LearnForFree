package com.learnforfree.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.learnforfree.domain.Lesson;

/** Request and response shapes for the admin area. */
public final class AdminViews {

    private AdminViews() {
    }

    // ---- requests ----------------------------------------------------------

    public record SkillRequest(
            @NotBlank @Size(max = 120) String title,
            @Size(max = 60) @Pattern(regexp = "^$|^[a-z0-9]+(-[a-z0-9]+)*$",
                    message = "may only contain lowercase letters, digits and dashes") String slug,
            @Size(max = 300) String summary,
            @Size(max = 10000) String description,
            @Pattern(regexp = "Beginner|Intermediate|Advanced") String level,
            @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "must be a hex colour like #1F6F50") String accent,
            boolean published) {
    }

    public record UnitRequest(@NotBlank @Size(max = 120) String title, @Size(max = 300) String summary) {
    }

    public record LessonRequest(
            @NotBlank @Size(max = 160) String title,
            @NotNull Lesson.Kind kind,
            @Size(max = 200000) String body,
            @Size(max = 500) String videoLink,
            Integer durationMinutes) {
    }

    public record QuestionRequest(
            @NotBlank @Size(max = 1000) String prompt,
            @NotNull @Size(min = 2, max = 6, message = "must have between 2 and 6 answers")
            List<@NotBlank(message = "must not be empty") @Size(max = 300) String> options,
            @NotNull @Min(0) @Max(5) Integer correctIndex,
            @Size(max = 2000) String explanation) {
    }

    public record QuizSettingsRequest(@NotNull @Min(1) @Max(100) Integer passPercent) {
    }

    public record RoleRequest(@NotBlank @Pattern(regexp = "student|teacher|admin") String role) {
    }

    public record MoveRequest(@NotBlank @Pattern(regexp = "up|down") String direction) {
    }

    // ---- responses ---------------------------------------------------------

    public record AdminLesson(UUID id, String title, String kind, String body, String videoLink,
                              boolean hasVideoFile, String videoMime, Integer durationSeconds,
                              List<Views.ResourceView> resources, List<UUID> objectiveIds) {
    }

    public record AdminQuestion(UUID id, String prompt, List<String> options, int correctIndex, String explanation) {
    }

    public record AdminUnit(UUID id, String title, String summary, List<AdminLesson> lessons, int passPercent,
                            List<AdminQuestion> questions) {
    }

    public record AdminSkill(UUID id, String slug, String title, String summary, String description, String level,
                             String accent, boolean published, Instant updatedAt, List<AdminUnit> units,
                             List<ManageViews.ObjectiveAdmin> objectives) {
    }

    public record AdminUser(UUID id, String email, String fullName, String role, Instant createdAt,
                            Instant lastSeenAt, long lessonsCompleted) {
    }

    public record Overview(long learners, long admins, long skills, long publishedSkills, long lessons,
                           long completions, long activeLearners7d, long quizAttempts, long quizPasses,
                           List<DayCount> completionsByDay, boolean uploadsEnabled, long teachers, long paths) {
    }

    /** Completions on one UTC day. */
    public record DayCount(LocalDate day, long count) {
    }

    public record UserPage(List<AdminUser> items, long total, int page, int size) {
    }

    /** A message to students, teachers or everyone. The link must be a path on this site, such as /dashboard. */
    public record AnnouncementRequest(@NotBlank @Size(max = 120) String title,
                                      @NotBlank @Size(max = 1000) String body,
                                      @Size(max = 300) String link,
                                      @NotBlank @Pattern(regexp = "all|students|teachers") String audience) {
    }
}
