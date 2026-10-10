package com.learnforfree.service;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Requests and responses for course authoring by teachers and admins (see ManageController). */
public final class ManageViews {

    private ManageViews() {
    }

    // ---- objectives ---------------------------------------------------------

    public record ObjectiveRequest(@NotBlank @Size(max = 300) String text) {
    }

    public record ObjectiveAdmin(UUID id, String text, int position) {
    }

    /** The objectives a lesson teaches, replacing any previous tags. */
    public record LessonObjectivesRequest(@NotNull @Size(max = 50) List<UUID> objectiveIds) {
    }

    // ---- markdown preview -----------------------------------------------------

    public record PreviewRequest(@Size(max = 200000) String markdown) {
    }

    public record PreviewView(String html) {
    }

    // ---- learning paths -----------------------------------------------------

    public record PathRequest(@NotBlank @Size(max = 120) String title, @Size(max = 300) String summary,
                              boolean published) {
    }

    /** The ordered course list of a path, replacing the previous one. */
    public record PathCoursesRequest(@NotNull @Size(max = 100) List<UUID> skillIds) {
    }

    public record PathCourseAdmin(UUID skillId, String slug, String title, boolean published) {
    }

    public record PathAdmin(UUID id, String slug, String title, String summary, boolean published,
                            List<PathCourseAdmin> courses) {
    }
}
