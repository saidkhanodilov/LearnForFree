package com.learnforfree.service;

import java.util.List;
import java.util.UUID;

import org.springframework.web.multipart.MultipartFile;
import org.springframework.stereotype.Service;

import com.learnforfree.domain.Lesson;
import com.learnforfree.domain.QuizQuestion;
import com.learnforfree.domain.Resource;
import com.learnforfree.domain.Skill;
import com.learnforfree.domain.Unit;
import com.learnforfree.repo.LessonRepository;
import com.learnforfree.repo.QuizQuestionRepository;
import com.learnforfree.repo.ResourceRepository;
import com.learnforfree.repo.SkillRepository;
import com.learnforfree.repo.UnitRepository;
import com.learnforfree.security.CurrentUser;
import com.learnforfree.service.AdminViews.AdminSkill;
import com.learnforfree.service.AdminViews.LessonRequest;
import com.learnforfree.service.AdminViews.QuestionRequest;
import com.learnforfree.service.AdminViews.QuizSettingsRequest;
import com.learnforfree.service.AdminViews.SkillRequest;
import com.learnforfree.service.AdminViews.UnitRequest;

/**
 * The gatekeeper for course authoring. Every write goes through here: it checks that the caller is an admin, or
 * a teacher who owns the course, and then does the work in AdminService. Keeping the rule in one place means a new
 * endpoint cannot forget it.
 */
@Service
public class ContentManager {

    private final AdminService admin;
    private final SkillRepository skills;
    private final UnitRepository units;
    private final LessonRepository lessons;
    private final QuizQuestionRepository questions;
    private final ResourceRepository resources;

    public ContentManager(AdminService admin, SkillRepository skills, UnitRepository units, LessonRepository lessons,
                          QuizQuestionRepository questions, ResourceRepository resources) {
        this.admin = admin;
        this.skills = skills;
        this.units = units;
        this.lessons = lessons;
        this.questions = questions;
        this.resources = resources;
    }

    // ---- who may edit what ----------------------------------------------------

    /** Admins may edit any course. A teacher may edit only a course they own. */
    static boolean canEdit(Skill skill, CurrentUser user) {
        return user.admin() || (user.teacher() && user.id() != null && user.id().equals(skill.getOwnerId()));
    }

    static void requireManager(CurrentUser user) {
        if (!user.manager()) throw ApiException.forbidden("Only teachers and admins can edit courses");
    }

    /** Returns the course, or 404 when the caller may not edit it. A 404 hides whether the id exists at all. */
    public Skill requireSkill(UUID skillId, CurrentUser user) {
        requireManager(user);
        Skill skill = skills.findById(skillId).orElseThrow(() -> ApiException.notFound("Course"));
        if (!canEdit(skill, user)) throw ApiException.notFound("Course");
        return skill;
    }

    private Skill requireUnit(UUID unitId, CurrentUser user) {
        Unit unit = units.findById(unitId).orElseThrow(() -> ApiException.notFound("Unit"));
        return requireSkill(unit.getSkillId(), user);
    }

    private Skill requireLesson(UUID lessonId, CurrentUser user) {
        Lesson lesson = lessons.findById(lessonId).orElseThrow(() -> ApiException.notFound("Lesson"));
        return requireUnit(lesson.getUnitId(), user);
    }

    /** The course a lesson belongs to, after checking the caller may edit it. Used by objective tagging. */
    public Skill skillOfLesson(UUID lessonId, CurrentUser user) {
        return requireLesson(lessonId, user);
    }

    private Skill requireQuestion(UUID questionId, CurrentUser user) {
        QuizQuestion question = questions.findById(questionId).orElseThrow(() -> ApiException.notFound("Question"));
        return requireUnit(question.getUnitId(), user);
    }

    private Skill requireResource(UUID resourceId, CurrentUser user) {
        Resource resource = resources.findById(resourceId).orElseThrow(() -> ApiException.notFound("File"));
        return requireLesson(resource.getLessonId(), user);
    }

    /** Only admins may reorder courses, because the order is shared by everyone. */
    private static void requireAdmin(CurrentUser user, String what) {
        if (!user.admin()) throw ApiException.forbidden("Only admins can change the " + what + " order");
    }

    // ---- courses --------------------------------------------------------------

    public List<Views.SkillCard> listCourses(CurrentUser user) {
        requireManager(user);
        return admin.listSkills(user.admin() ? null : user.id());
    }

    public AdminSkill skill(UUID id, CurrentUser user) {
        requireSkill(id, user);
        return admin.skill(id);
    }

    public AdminSkill createSkill(SkillRequest req, CurrentUser user) {
        requireManager(user);
        return admin.createSkill(req, user.id());
    }

    public AdminSkill updateSkill(UUID id, SkillRequest req, CurrentUser user) {
        requireSkill(id, user);
        return admin.updateSkill(id, req);
    }

    public void deleteSkill(UUID id, CurrentUser user) {
        requireSkill(id, user);
        admin.deleteSkill(id);
    }

    public void moveSkill(UUID id, String direction, CurrentUser user) {
        requireAdmin(user, "course");
        requireSkill(id, user);
        admin.moveSkill(id, direction);
    }

    // ---- units ----------------------------------------------------------------

    public AdminSkill createUnit(UUID skillId, UnitRequest req, CurrentUser user) {
        requireSkill(skillId, user);
        return admin.createUnit(skillId, req);
    }

    public AdminSkill updateUnit(UUID id, UnitRequest req, CurrentUser user) {
        requireUnit(id, user);
        return admin.updateUnit(id, req);
    }

    public AdminSkill deleteUnit(UUID id, CurrentUser user) {
        requireUnit(id, user);
        return admin.deleteUnit(id);
    }

    public AdminSkill moveUnit(UUID id, String direction, CurrentUser user) {
        requireUnit(id, user);
        return admin.moveUnit(id, direction);
    }

    public AdminSkill updateQuizSettings(UUID unitId, QuizSettingsRequest req, CurrentUser user) {
        requireUnit(unitId, user);
        return admin.updateQuizSettings(unitId, req);
    }

    // ---- quiz questions -------------------------------------------------------

    public AdminSkill createQuestion(UUID unitId, QuestionRequest req, CurrentUser user) {
        requireUnit(unitId, user);
        return admin.createQuestion(unitId, req);
    }

    public AdminSkill updateQuestion(UUID id, QuestionRequest req, CurrentUser user) {
        requireQuestion(id, user);
        return admin.updateQuestion(id, req);
    }

    public AdminSkill deleteQuestion(UUID id, CurrentUser user) {
        requireQuestion(id, user);
        return admin.deleteQuestion(id);
    }

    public AdminSkill moveQuestion(UUID id, String direction, CurrentUser user) {
        requireQuestion(id, user);
        return admin.moveQuestion(id, direction);
    }

    // ---- lessons --------------------------------------------------------------

    public AdminSkill createLesson(UUID unitId, LessonRequest req, CurrentUser user) {
        requireUnit(unitId, user);
        return admin.createLesson(unitId, req);
    }

    public AdminSkill updateLesson(UUID id, LessonRequest req, CurrentUser user) {
        requireLesson(id, user);
        return admin.updateLesson(id, req);
    }

    public AdminSkill deleteLesson(UUID id, CurrentUser user) {
        requireLesson(id, user);
        return admin.deleteLesson(id);
    }

    public AdminSkill moveLesson(UUID id, String direction, CurrentUser user) {
        requireLesson(id, user);
        return admin.moveLesson(id, direction);
    }

    // ---- media ----------------------------------------------------------------

    public AdminSkill uploadVideo(UUID lessonId, MultipartFile file, CurrentUser user) {
        requireLesson(lessonId, user);
        return admin.uploadVideo(lessonId, file);
    }

    public AdminSkill removeVideo(UUID lessonId, CurrentUser user) {
        requireLesson(lessonId, user);
        return admin.removeVideo(lessonId);
    }

    public AdminSkill uploadResource(UUID lessonId, String title, MultipartFile file, CurrentUser user) {
        requireLesson(lessonId, user);
        return admin.uploadResource(lessonId, title, file);
    }

    public AdminSkill deleteResource(UUID id, CurrentUser user) {
        requireResource(id, user);
        return admin.deleteResource(id);
    }
}
