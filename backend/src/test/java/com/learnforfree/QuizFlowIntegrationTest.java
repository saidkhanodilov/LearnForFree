package com.learnforfree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.learnforfree.domain.Lesson;
import com.learnforfree.repo.ProfileRepository;
import com.learnforfree.security.CurrentUser;
import com.learnforfree.service.AdminService;
import com.learnforfree.service.AdminViews;
import com.learnforfree.service.ApiException;
import com.learnforfree.service.CatalogService;
import com.learnforfree.service.ProgressService;
import com.learnforfree.service.QuizService;
import com.learnforfree.service.Views;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * Boots the whole app against a real PostgreSQL 17, runs the Flyway
 * migrations and walks through authoring and taking a unit quiz.
 */
@SpringBootTest(properties = {
        "lff.supabase.url=http://127.0.0.1:9",  // unreachable on purpose: storage calls just log a warning
        "lff.supabase.publishable-key=test",
        "lff.supabase.secret-key=test",
        "lff.admin-emails=",
        "lff.native-tool.inspector-path=missing"})
class QuizFlowIntegrationTest {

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

    @Autowired AdminService admin;
    @Autowired QuizService quizzes;
    @Autowired CatalogService catalog;
    @Autowired ProgressService progress;
    @Autowired ProfileRepository profiles;

    @Test
    void authorAndTakeAUnitQuiz() throws SQLException {
        CurrentUser learner = newLearner("learner@example.com");

        var skill = admin.createSkill(new AdminViews.SkillRequest("Core Java", "", "Basics", "**Hi**",
                "Beginner", "#1F6F50", false));
        skill = admin.createUnit(skill.id(), new AdminViews.UnitRequest("Variables", ""));
        UUID unitId = skill.units().get(0).id();
        admin.createLesson(unitId, new AdminViews.LessonRequest("Primitive types", Lesson.Kind.ARTICLE,
                "Text", null, 5));
        admin.createQuestion(unitId, new AdminViews.QuestionRequest("Which type holds whole numbers?",
                List.of("int", "String", "boolean"), 0, "int is a 32-bit integer."));
        admin.createQuestion(unitId, new AdminViews.QuestionRequest("Is String a primitive?",
                List.of("Yes", "No"), 1, ""));
        skill = admin.updateQuizSettings(unitId, new AdminViews.QuizSettingsRequest(100));
        assertThat(skill.units().get(0).questions()).hasSize(2);
        assertThat(skill.units().get(0).passPercent()).isEqualTo(100);

        // Drafts are hidden from learners.
        assertThatThrownBy(() -> quizzes.quiz(unitId, learner)).isInstanceOf(ApiException.class);
        admin.updateSkill(skill.id(), new AdminViews.SkillRequest("Core Java", "core-java", "Basics", "",
                "Beginner", "#1F6F50", true));

        Views.QuizView quiz = quizzes.quiz(unitId, learner);
        assertThat(quiz.questions()).hasSize(2);
        assertThat(quiz.status().bestPercent()).isNull();
        UUID q1 = quiz.questions().get(0).id();
        UUID q2 = quiz.questions().get(1).id();

        Views.QuizResult fail = quizzes.submit(unitId, Map.of(q1, 0, q2, 0), learner);
        assertThat(fail.score()).isEqualTo(1);
        assertThat(fail.passed()).isFalse();
        assertThat(fail.results().get(1).correctIndex()).isEqualTo(1);

        Views.QuizResult pass = quizzes.submit(unitId, Map.of(q1, 0, q2, 1), learner);
        assertThat(pass.percent()).isEqualTo(100);
        assertThat(pass.passed()).isTrue();

        // Out-of-range answers are treated as unanswered, not as errors.
        assertThat(quizzes.submit(unitId, Map.of(q1, 99), learner).score()).isZero();

        Views.SkillOutline outline = catalog.outline("core-java", learner);
        Views.QuizSummary summary = outline.units().get(0).quiz();
        assertThat(summary.questionCount()).isEqualTo(2);
        assertThat(summary.passed()).isTrue();
        assertThat(summary.bestPercent()).isEqualTo(100);

        UUID lessonId = outline.units().get(0).lessons().get(0).id();
        progress.setCompleted(lessonId, learner, true);
        Views.Dashboard dash = progress.dashboard(learner);
        assertThat(dash.stats().quizzesPassed()).isEqualTo(1);
        assertThat(dash.stats().lessonsCompleted()).isEqualTo(1);
        assertThat(catalog.lesson(lessonId, learner).unitQuiz().passed()).isTrue();

        // Validation and reordering on the admin side.
        assertThatThrownBy(() -> admin.createQuestion(unitId, new AdminViews.QuestionRequest("Bad",
                List.of("a", "b"), 3, ""))).isInstanceOf(ApiException.class);
        skill = admin.moveQuestion(q2, "up");
        assertThat(skill.units().get(0).questions().get(0).id()).isEqualTo(q2);

        // Deleting the skill cascades through units, questions and attempts.
        admin.deleteSkill(skill.id());
        assertThatThrownBy(() -> quizzes.quiz(unitId, learner)).isInstanceOf(ApiException.class);
    }

    private CurrentUser newLearner(String email) throws SQLException {
        UUID id = UUID.randomUUID();
        try (Connection c = PG.getPostgresDatabase().getConnection(); Statement st = c.createStatement()) {
            st.execute("insert into auth.users (id) values ('" + id + "')");
        }
        profiles.insertIfMissing(id, email, "Test Learner");
        return new CurrentUser(id, false);
    }
}
