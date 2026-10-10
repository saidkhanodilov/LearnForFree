package com.learnforfree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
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

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * The catalogue is cached in memory. An admin edit must still reach learners on
 * the very next request, so the cache is invalidated when content commits.
 */
@SpringBootTest(properties = {
        "lff.supabase.url=http://127.0.0.1:9",  // unreachable on purpose: storage calls just log a warning
        "lff.supabase.publishable-key=test",
        "lff.supabase.secret-key=test",
        "lff.admin-emails=",
        "lff.native-tool.inspector-path=missing",
        "lff.catalog.cache-ttl=PT1H"})  // long TTL: only explicit invalidation can refresh the cache in this test
class CatalogCacheIntegrationTest {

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
    @Autowired CatalogService catalog;
    @Autowired ProfileRepository profiles;

    @Test
    void learnersSeeAdminChangesOnTheNextRequest() throws SQLException {
        CurrentUser learner = newLearner("cache-learner@example.com");

        var skill = admin.createSkill(new AdminViews.SkillRequest("Cache Demo", "cache-demo", "", "", "Beginner",
                "#1F6F50", false));
        // A draft is not listed for learners, even though the catalogue has been read and cached.
        assertThat(catalog.listSkills(learner)).noneMatch(s -> s.slug().equals("cache-demo"));

        admin.updateSkill(skill.id(), new AdminViews.SkillRequest("Cache Demo", "cache-demo", "", "", "Beginner",
                "#1F6F50", true));
        assertThat(catalog.listSkills(learner)).anyMatch(s -> s.slug().equals("cache-demo"));

        skill = admin.createUnit(skill.id(), new AdminViews.UnitRequest("Unit one", ""));
        UUID unitId = skill.units().get(0).id();
        admin.createLesson(unitId, new AdminViews.LessonRequest("Old title", Lesson.Kind.ARTICLE, "Body", null, 5));
        UUID lessonId = catalog.outline("cache-demo", learner).units().get(0).lessons().get(0).id();
        assertThat(catalog.outline("cache-demo", learner).units().get(0).lessons().get(0).title())
                .isEqualTo("Old title");

        admin.updateLesson(lessonId, new AdminViews.LessonRequest("New title", Lesson.Kind.ARTICLE, "Body", null, 5));
        assertThat(catalog.outline("cache-demo", learner).units().get(0).lessons().get(0).title())
                .isEqualTo("New title");
        assertThat(catalog.lesson(lessonId, learner).title()).isEqualTo("New title");

        // Unpublishing hides the course from learners again.
        admin.updateSkill(skill.id(), new AdminViews.SkillRequest("Cache Demo", "cache-demo", "", "", "Beginner",
                "#1F6F50", false));
        assertThatThrownBy(() -> catalog.outline("cache-demo", learner)).isInstanceOf(ApiException.class);
        assertThat(catalog.listSkills(learner)).noneMatch(s -> s.slug().equals("cache-demo"));
    }

    private CurrentUser newLearner(String email) throws SQLException {
        UUID id = UUID.randomUUID();
        try (Connection c = PG.getPostgresDatabase().getConnection(); Statement st = c.createStatement()) {
            st.execute("insert into auth.users (id) values ('" + id + "')");
        }
        profiles.insertIfMissing(id, email, "Cache Learner");
        return new CurrentUser(id, false);
    }
}
