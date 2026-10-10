package com.learnforfree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.learnforfree.domain.Lesson;
import com.learnforfree.domain.Profile;
import com.learnforfree.repo.ProfileRepository;
import com.learnforfree.security.CurrentUser;
import com.learnforfree.service.AdminService;
import com.learnforfree.service.AdminViews;
import com.learnforfree.service.ApiException;
import com.learnforfree.service.CatalogService;
import com.learnforfree.service.ProgressService;
import com.learnforfree.service.PushGateway;
import com.learnforfree.service.ReminderDispatcher;
import com.learnforfree.service.ReminderService;
import com.learnforfree.service.Views;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * Streaks, XP, reminders and the admin dashboard numbers, against a real PostgreSQL.
 * The push network is replaced by a mock, so the test can check exactly what would be sent.
 */
@SpringBootTest(properties = {
        "lff.supabase.url=http://127.0.0.1:9",  // unreachable on purpose: storage calls just log a warning
        "lff.supabase.publishable-key=test",
        "lff.supabase.secret-key=test",
        "lff.admin-emails=",
        "lff.native-tool.inspector-path=missing",
        "lff.push.check-every=PT1H"})
class EngagementIntegrationTest {

    static final EmbeddedPostgres PG;

    static {
        try {
            PG = EmbeddedPostgres.builder().start();
            // Supabase provides auth.users; the stub lets our foreign keys resolve.
            try (Connection c = PG.getPostgresDatabase().getConnection(); Statement st = c.createStatement()) {
                st.execute("create schema auth; create table auth.users (id uuid primary key)");
            }
        } catch (IOException | SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> PG.getJdbcUrl("postgres", "postgres"));
        r.add("spring.datasource.username", () -> "postgres");
        r.add("spring.datasource.password", () -> "postgres");
    }

    @AfterAll
    static void stop() throws IOException {
        PG.close();
    }

    @MockitoBean PushGateway gateway;

    @Autowired AdminService admin;
    @Autowired CatalogService catalog;
    @Autowired ProgressService progress;
    @Autowired ReminderService reminders;
    @Autowired ReminderDispatcher dispatcher;
    @Autowired ProfileRepository profileRepo;

    @Test
    void streakXpAndTodayFollowTheLearnersDay() throws SQLException {
        CurrentUser learner = newLearner("streak@example.com");
        UUID lessonId = publishedLesson("streak-course", learner);

        progress.setCompleted(lessonId, learner, true);

        Views.Dashboard dash = progress.dashboard(learner, ZoneOffset.UTC);
        assertThat(dash.stats().lessonsToday()).isEqualTo(1);
        assertThat(dash.stats().streakDays()).isEqualTo(1);
        assertThat(dash.stats().xp()).isEqualTo(10);
        assertThat(dash.stats().dailyGoal()).isEqualTo(1);

        Views.Summary summary = progress.summary(learner, ZoneOffset.UTC);
        assertThat(summary.streakDays()).isEqualTo(1);
        assertThat(summary.lessonsToday()).isEqualTo(1);
    }

    @Test
    void remindersGoOutOnceAndOnlyToLearnersWhoHaveNotStudiedToday() throws Exception {
        when(gateway.available()).thenReturn(true);
        when(gateway.send(anyString(), anyString(), anyString(), anyString())).thenReturn(201);
        String idleDevice = "https://fcm.googleapis.com/fcm/send/idle-" + UUID.randomUUID();
        String studiedDevice = "https://fcm.googleapis.com/fcm/send/studied-" + UUID.randomUUID();

        CurrentUser idle = newLearner("idle@example.com");
        remindable(idle, idleDevice);

        CurrentUser studied = newLearner("studied@example.com");
        UUID lessonId = publishedLesson("reminder-course-" + UUID.randomUUID().toString().substring(0, 8), studied);
        progress.setCompleted(lessonId, studied, true);
        remindable(studied, studiedDevice);

        Instant now = Instant.now();
        dispatcher.sendDue(now);

        // The idle learner gets one reminder, phrased for someone with no streak yet.
        verify(gateway, times(1)).send(eq(idleDevice), anyString(), anyString(),
                contains("Start a learning streak today"));
        // The learner who studied today is skipped.
        verify(gateway, never()).send(eq(studiedDevice), anyString(), anyString(), anyString());

        // A second check on the same day must not send again.
        dispatcher.sendDue(now);
        verify(gateway, times(1)).send(eq(idleDevice), anyString(), anyString(), anyString());
    }

    @Test
    void subscriptionsMustUseHttpsAndValidKeys() throws SQLException {
        CurrentUser learner = newLearner("keys@example.com");
        assertThatThrownBy(() -> reminders.subscribe(learner.id(), "http://insecure.example/device",
                "p256dh_example_key_123456", "auth_example_1234"))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> reminders.subscribe(learner.id(), "https://fcm.googleapis.com/fcm/send/device",
                "not valid!", "auth_example_1234"))
                .isInstanceOf(ApiException.class);
        // The server must never be pointed at arbitrary addresses, such as internal services or cloud metadata.
        assertThatThrownBy(() -> reminders.subscribe(learner.id(), "https://169.254.169.254/latest/meta-data",
                "p256dh_example_key_123456", "auth_example_1234"))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> reminders.subscribe(learner.id(), "https://fcm.googleapis.com.attacker.example/send",
                "p256dh_example_key_123456", "auth_example_1234"))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void adminOverviewCountsAndPagesLearners() throws SQLException {
        CurrentUser learner = newLearner("overview-" + UUID.randomUUID() + "@example.com");
        progress.setCompleted(publishedLesson("overview-course-" + UUID.randomUUID().toString().substring(0, 8), learner),
                learner, true);

        AdminViews.Overview overview = admin.overview();
        assertThat(overview.completionsByDay()).hasSize(14);
        assertThat(overview.completionsByDay().get(13).count()).isGreaterThanOrEqualTo(1);
        assertThat(overview.activeLearners7d()).isGreaterThanOrEqualTo(1);

        AdminViews.UserPage page = admin.users("", 0, 5);
        assertThat(page.items()).hasSizeLessThanOrEqualTo(5);
        assertThat(page.total()).isGreaterThanOrEqualTo(1);

        AdminViews.UserPage matching = admin.users("overview-", 0, 50);
        assertThat(matching.items()).isNotEmpty();
        assertThat(matching.items()).allMatch(u -> u.email().contains("overview-"));
    }

    /** Creates a published one-lesson course for the learner to study. Returns the lesson id. */
    private UUID publishedLesson(String slug, CurrentUser learner) {
        var skill = admin.createSkill(new AdminViews.SkillRequest("Course " + slug, slug, "", "", "Beginner",
                "#1F6F50", true));
        skill = admin.createUnit(skill.id(), new AdminViews.UnitRequest("Unit", ""));
        admin.createLesson(skill.units().get(0).id(),
                new AdminViews.LessonRequest("Lesson", Lesson.Kind.ARTICLE, "Body", null, 5));
        return catalog.outline(slug, learner).units().get(0).lessons().get(0).id();
    }

    /** Turns reminders on for midnight UTC (always past the reminder time) and registers one device. */
    private void remindable(CurrentUser user, String endpoint) {
        Profile p = profileRepo.findById(user.id()).orElseThrow();
        p.setTimeZone("UTC");
        p.setReminderHour(0);
        p.setRemindersEnabled(true);
        p.setLastRemindedOn(null);
        profileRepo.save(p);
        reminders.subscribe(user.id(), endpoint, "p256dh_example_key_123456", "auth_example_1234");
    }

    private CurrentUser newLearner(String email) throws SQLException {
        UUID id = UUID.randomUUID();
        try (Connection c = PG.getPostgresDatabase().getConnection(); Statement st = c.createStatement()) {
            st.execute("insert into auth.users (id) values ('" + id + "')");
        }
        profileRepo.insertIfMissing(id, email, "Test Learner");
        return new CurrentUser(id, false);
    }
}
