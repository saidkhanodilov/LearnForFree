package com.learnforfree.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** JSON shapes returned by the API. */
public final class Views {

    private Views() {
    }

    public record SkillCard(UUID id, String slug, String title, String summary, String level, String accent,
                            boolean published, int unitCount, int lessonCount, int totalMinutes,
                            int completedLessons) {
    }

    public record LessonItem(UUID id, String title, String kind, Integer durationSeconds, boolean completed) {
    }

    public record UnitOutline(UUID id, String title, String summary, int completedLessons, List<LessonItem> lessons,
                              QuizSummary quiz) {
    }

    /** A unit's quiz as seen in outlines; {@code bestPercent} is null until the first attempt. */
    public record QuizSummary(int questionCount, int passPercent, boolean passed, Integer bestPercent) {
    }

    public record QuizQuestionView(UUID id, String prompt, List<String> options) {
    }

    public record QuizView(UUID unitId, String unitTitle, int unitNumber, SkillRef skill, int passPercent,
                           List<QuizQuestionView> questions, QuizSummary status, UUID nextLessonId) {
    }

    public record QuestionResult(UUID questionId, Integer selectedIndex, int correctIndex, boolean correct,
                                 String explanation) {
    }

    public record QuizResult(int score, int total, int percent, int passPercent, boolean passed,
                             List<QuestionResult> results) {
    }

    /** One learning objective and whether this learner has achieved it. */
    public record ObjectiveView(UUID id, String text, boolean achieved) {
    }

    public record SkillOutline(UUID id, String slug, String title, String summary, String descriptionHtml,
                               String level, String accent, boolean published, int totalLessons,
                               int completedLessons, UUID nextLessonId, List<UnitOutline> units,
                               List<ObjectiveView> objectives) {
    }

    public record VideoView(String type, String url, String mime) {
    }

    public record ResourceView(UUID id, String title, String fileName, String mimeType, long sizeBytes) {
    }

    public record SkillRef(String slug, String title, String accent) {
    }

    public record UnitRef(UUID id, String title, int number) {
    }

    public record LessonView(UUID id, String title, String kind, String bodyHtml, VideoView video,
                             Integer durationSeconds, List<ResourceView> resources, boolean completed,
                             SkillRef skill, UnitRef unit, List<LessonItem> unitLessons, UUID prevLessonId,
                             UUID nextLessonId, int skillTotalLessons, int skillCompletedLessons,
                             QuizSummary unitQuiz, List<ObjectiveView> objectives) {
    }

    public record Me(UUID id, String email, String fullName, String role, Instant createdAt) {
    }

    public record Stats(int lessonsCompleted, int skillsStarted, int skillsCompleted, int minutesLearned,
                        int quizzesPassed, int streakDays, int xp, int lessonsToday, int dailyGoal) {
    }

    /** Reminder settings as the learner sees them. */
    public record Reminders(boolean available, boolean enabled, int hour, long devices) {
    }

    /** The small amount of state the app shell needs on every page: header chips, admin link, reminders. */
    public record Summary(String fullName, boolean admin, int streakDays, int xp, int lessonsToday, int dailyGoal,
                          Reminders reminders, boolean teacher) {
    }

    public record ContinueItem(String slug, String title, String accent, int completedLessons, int totalLessons,
                               UUID nextLessonId, String nextLessonTitle) {
    }

    public record RecentItem(UUID lessonId, String lessonTitle, String skillTitle, String skillSlug,
                             Instant completedAt) {
    }

    /** A learning path as a learner sees it on the dashboard or the paths page. */
    public record PathCard(String slug, String title, String summary, int courseCount, int completedLessons,
                           int totalLessons, int percent) {
    }

    public record PathCourse(String slug, String title, String accent, String summary, int completedLessons,
                             int totalLessons, int percent, boolean completed) {
    }

    public record PathDetail(String slug, String title, String summary, int completedLessons, int totalLessons,
                             int percent, String nextCourseSlug, List<PathCourse> courses) {
    }

    public record Dashboard(Me me, Stats stats, List<ContinueItem> continueLearning, List<RecentItem> recent,
                            List<SkillCard> explore, List<PathCard> paths) {
    }

    /** One announcement as a learner sees it. */
    public record AnnouncementView(UUID id, String title, String body, String link, String audience, Instant createdAt,
                                   boolean unread) {
    }

    public record AnnouncementFeed(List<AnnouncementView> items, int unread) {
    }

    public record DownloadLink(String url) {
    }
}
