package com.learnforfree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.learnforfree.domain.Lesson;
import com.learnforfree.repo.ProfileRepository;
import com.learnforfree.security.CurrentUser;
import com.learnforfree.service.AdminService;
import com.learnforfree.service.AdminViews;
import com.learnforfree.service.ApiException;
import com.learnforfree.service.AnnouncementService;
import com.learnforfree.service.CatalogService;
import com.learnforfree.service.ClassReport;
import com.learnforfree.service.ContentManager;
import com.learnforfree.service.ManageViews;
import com.learnforfree.service.ObjectiveService;
import com.learnforfree.service.PathService;
import com.learnforfree.service.ProgressService;
import com.learnforfree.service.PushGateway;
import com.learnforfree.service.Views;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * The teacher journey end to end: building courses, the ownership rules that keep teachers to their own content,
 * objectives and learner checklists, class reports, learning paths and announcements. Runs on a real PostgreSQL.
 */
@SpringBootTest(properties = {
        "lff.supabase.url=http://127.0.0.1:9",
        "lff.supabase.publishable-key=test",
        "lff.supabase.secret-key=test",
        "lff.admin-emails=",
        "lff.native-tool.inspector-path=missing"})
class TeacherWorkflowIntegrationTest {

    static final EmbeddedPostgres PG;

    static {
        try {
            PG = EmbeddedPostgres.builder().start();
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

    /** Push is not under test here, so announcements never try to reach a push service. */
    @MockitoBean PushGateway gateway;

    @Autowired AdminService admin;
    @Autowired ContentManager content;
    @Autowired ObjectiveService objectives;
    @Autowired PathService paths;
    @Autowired AnnouncementService announcements;
    @Autowired ClassReport report;
    @Autowired CatalogService catalog;
    @Autowired ProgressService progress;
    @Autowired ProfileRepository profileRepo;

    @Test
    void teachersOwnTheirCoursesAndOnlyAdminsReorderThem() throws SQLException {
        CurrentUser teacher = newUser("owner-" + UUID.randomUUID() + "@example.com", "teacher");
        CurrentUser other = newUser("other-" + UUID.randomUUID() + "@example.com", "teacher");

        var skill = content.createSkill(course("Owned " + unique(), true), teacher);
        UUID skillId = skill.id();

        assertThatThrownBy(() -> content.updateSkill(skillId, course("Hijack", true), other))
                .satisfies(e -> assertThat(((ApiException) e).status()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> content.createUnit(skillId, new AdminViews.UnitRequest("Sneaky", ""), other))
                .satisfies(e -> assertThat(((ApiException) e).status()).isEqualTo(HttpStatus.NOT_FOUND));

        skill = content.createUnit(skillId, new AdminViews.UnitRequest("Unit", ""), teacher);
        UUID unitId = skill.units().get(0).id();
        content.createLesson(unitId, new AdminViews.LessonRequest("Lesson", Lesson.Kind.ARTICLE, "Body", null, 5), teacher);

        assertThatThrownBy(() -> content.moveSkill(skillId, "up", teacher))
                .satisfies(e -> assertThat(((ApiException) e).status()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThat(content.listCourses(teacher)).extracting(Views.SkillCard::id).contains(skillId);
        assertThat(content.listCourses(other)).extracting(Views.SkillCard::id).doesNotContain(skillId);
    }

    @Test
    void objectivesTellLearnersWhatTheyAreSupposedToKnowAndTeachersSeeTheClass() throws SQLException {
        CurrentUser teacher = newUser("class-" + UUID.randomUUID() + "@example.com", "teacher");
        CurrentUser learner = newUser("learner-" + UUID.randomUUID() + "@example.com", "student");

        String slug = "objectives-" + unique();
        var skill = content.createSkill(course("Objectives " + unique(), true), teacher);
        UUID skillId = skill.id();
        slugOf(skillId, slug);
        skill = content.createUnit(skillId, new AdminViews.UnitRequest("Unit", ""), teacher);
        UUID unitId = skill.units().get(0).id();
        content.createLesson(unitId, new AdminViews.LessonRequest("First", Lesson.Kind.ARTICLE, "one", null, 5), teacher);
        content.createLesson(unitId, new AdminViews.LessonRequest("Second", Lesson.Kind.ARTICLE, "two", null, 5), teacher);
        UUID lesson1 = lessonAt(skillId, 0);
        UUID lesson2 = lessonAt(skillId, 1);

        objectives.create(skillId, "Explain a primitive type", teacher);
        objectives.create(skillId, "Write a method", teacher);
        List<ManageViews.ObjectiveAdmin> list = objectives.list(skillId, teacher);
        UUID typesObjective = list.get(0).id();
        UUID methodsObjective = list.get(1).id();

        objectives.tagLesson(lesson1, List.of(typesObjective), teacher);
        objectives.tagLesson(lesson2, List.of(typesObjective, methodsObjective), teacher);

        // An objective from another course cannot be attached to this lesson.
        var otherCourse = content.createSkill(course("Elsewhere " + unique(), true), teacher);
        objectives.create(otherCourse.id(), "Something else", teacher);
        UUID foreign = objectives.list(otherCourse.id(), teacher).get(0).id();
        assertThatThrownBy(() -> objectives.tagLesson(lesson1, List.of(foreign), teacher))
                .satisfies(e -> assertThat(((ApiException) e).status()).isEqualTo(HttpStatus.BAD_REQUEST));

        progress.setCompleted(lesson1, learner, true);
        Views.SkillOutline mid = catalog.outline(slug, learner);
        assertThat(mid.objectives()).extracting(Views.ObjectiveView::achieved).containsOnly(false);

        progress.setCompleted(lesson2, learner, true);
        Views.SkillOutline done = catalog.outline(slug, learner);
        assertThat(done.objectives()).extracting(Views.ObjectiveView::achieved).containsOnly(true);
        assertThat(catalog.lesson(lesson2, learner).objectives()).hasSize(2);

        ClassReport.CourseReport class1 = report.forCourse(skillId, teacher);
        assertThat(class1.learnerCount()).isEqualTo(1);
        assertThat(class1.learners().get(0).percent()).isEqualTo(100);
        assertThat(class1.learners().get(0).objectivesAchieved()).isEqualTo(2);
        assertThat(class1.objectives()).allMatch(o -> o.percent() == 100);

        assertThatThrownBy(() -> report.forCourse(skillId, newUser("nosy-" + UUID.randomUUID() + "@example.com", "teacher")))
                .satisfies(e -> assertThat(((ApiException) e).status()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void learningPathsChainCoursesAndTrackProgressAcrossThem() throws SQLException {
        CurrentUser teacher = newUser("path-" + UUID.randomUUID() + "@example.com", "teacher");
        CurrentUser otherTeacher = newUser("path-other-" + UUID.randomUUID() + "@example.com", "teacher");
        CurrentUser learner = newUser("path-learner-" + UUID.randomUUID() + "@example.com", "student");

        UUID first = courseWithOneLesson(teacher, "Path one " + unique());
        UUID second = courseWithOneLesson(teacher, "Path two " + unique());
        UUID theirs = courseWithOneLesson(otherTeacher, "Not yours " + unique());

        ManageViews.PathAdmin path = paths.create(new ManageViews.PathRequest("Journey " + unique(), "A path", true), teacher);
        assertThatThrownBy(() -> paths.setCourses(path.id(), List.of(first, theirs), teacher))
                .satisfies(e -> assertThat(((ApiException) e).status()).isEqualTo(HttpStatus.NOT_FOUND));
        paths.setCourses(path.id(), List.of(first, second), teacher);

        UUID firstLesson = lessonAt(first, 0);
        progress.setCompleted(firstLesson, learner, true);
        Views.PathDetail detail = paths.detail(path.slug(), learner);
        assertThat(detail.totalLessons()).isEqualTo(2);
        assertThat(detail.completedLessons()).isEqualTo(1);
        assertThat(detail.percent()).isEqualTo(50);
        assertThat(detail.nextCourseSlug()).isNotNull();
        assertThat(detail.courses()).extracting(Views.PathCourse::completed).containsExactly(true, false);

        paths.update(path.id(), new ManageViews.PathRequest("Journey", "A path", false), teacher);
        assertThatThrownBy(() -> paths.detail(path.slug(), learner))
                .satisfies(e -> assertThat(((ApiException) e).status()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void announcementsReachTheRightAudienceAndTrackWhatIsUnread() throws SQLException {
        CurrentUser admin = newUser("admin-" + UUID.randomUUID() + "@example.com", "admin");
        CurrentUser teacher = newUser("ann-teacher-" + UUID.randomUUID() + "@example.com", "teacher");
        CurrentUser learner = newUser("ann-learner-" + UUID.randomUUID() + "@example.com", "student");

        announcements.publish(new AdminViews.AnnouncementRequest("For teachers", "Office hours on Friday",
                "/teacher", "teachers"), admin);
        assertThat(announcements.feed(learner).items()).isEmpty();
        assertThat(announcements.feed(teacher).unread()).isEqualTo(1);

        assertThatThrownBy(() -> announcements.publish(new AdminViews.AnnouncementRequest("Sneaky", "Hi", "", "all"), teacher))
                .satisfies(e -> assertThat(((ApiException) e).status()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThatThrownBy(() -> announcements.publish(new AdminViews.AnnouncementRequest("Phish", "Click",
                "https://evil.example/login", "all"), admin))
                .satisfies(e -> assertThat(((ApiException) e).status()).isEqualTo(HttpStatus.BAD_REQUEST));

        announcements.publish(new AdminViews.AnnouncementRequest("Welcome", "Start your first path today",
                "/paths", "all"), admin);
        Views.AnnouncementFeed feed = announcements.feed(learner);
        assertThat(feed.unread()).isEqualTo(1);
        assertThat(feed.items()).hasSize(1);
        announcements.markSeen(learner);
        assertThat(announcements.feed(learner).unread()).isZero();
    }

    // ---- helpers --------------------------------------------------------------

    private static AdminViews.SkillRequest course(String title, boolean published) {
        return new AdminViews.SkillRequest(title, "", "Summary", "", "Beginner", "#1F6F50", published);
    }

    private UUID courseWithOneLesson(CurrentUser owner, String title) {
        var skill = content.createSkill(course(title, true), owner);
        var withUnit = content.createUnit(skill.id(), new AdminViews.UnitRequest("Unit", ""), owner);
        content.createLesson(withUnit.units().get(0).id(),
                new AdminViews.LessonRequest("Lesson", Lesson.Kind.ARTICLE, "Body", null, 5), owner);
        return skill.id();
    }

    /** Sets the course slug through the admin path, so the learner-facing lookup by slug works. */
    private void slugOf(UUID skillId, String slug) {
        var current = admin.skill(skillId);
        admin.updateSkill(skillId, new AdminViews.SkillRequest(current.title(), slug, current.summary(),
                current.description(), current.level(), current.accent(), current.published()));
    }

    private UUID lessonAt(UUID skillId, int index) {
        var skill = admin.skill(skillId);
        return skill.units().stream().flatMap(u -> u.lessons().stream()).toList().get(index).id();
    }

    private static String unique() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private CurrentUser newUser(String email, String role) throws SQLException {
        UUID id = UUID.randomUUID();
        try (Connection c = PG.getPostgresDatabase().getConnection(); Statement st = c.createStatement()) {
            st.execute("insert into auth.users (id) values ('" + id + "')");
        }
        profileRepo.insertIfMissing(id, email, "Test " + role);
        admin.setRole(id, role, UUID.randomUUID());
        return new CurrentUser(id, "admin".equals(role), "teacher".equals(role));
    }
}
