package com.learnforfree.web;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.learnforfree.security.CurrentUser;
import com.learnforfree.service.AdminService;
import com.learnforfree.service.AdminViews;
import com.learnforfree.service.AdminViews.AdminSkill;
import com.learnforfree.service.Views;

/** Admin-only API. Access is enforced in SecurityConfig (ROLE_ADMIN for /api/admin/**). */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService admin;

    public AdminController(AdminService admin) {
        this.admin = admin;
    }

    @GetMapping("/overview")
    public AdminViews.Overview overview() {
        return admin.overview();
    }

    /** One page of learners. Pages are capped at 100 so one request can never pull the whole table. */
    @GetMapping("/users")
    public AdminViews.UserPage users(@RequestParam(defaultValue = "") String q,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "25") int size) {
        return admin.users(q, Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }

    @PutMapping("/users/{id}/role")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setRole(@PathVariable UUID id, @Valid @RequestBody AdminViews.RoleRequest req, Authentication auth) {
        admin.setRole(id, req.role(), CurrentUser.from(auth).id());
    }

    // skills

    @GetMapping("/skills")
    public List<Views.SkillCard> skills() {
        return admin.listSkills();
    }

    @GetMapping("/skills/{id}")
    public AdminSkill skill(@PathVariable UUID id) {
        return admin.skill(id);
    }

    @PostMapping("/skills")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminSkill createSkill(@Valid @RequestBody AdminViews.SkillRequest req) {
        return admin.createSkill(req);
    }

    @PutMapping("/skills/{id}")
    public AdminSkill updateSkill(@PathVariable UUID id, @Valid @RequestBody AdminViews.SkillRequest req) {
        return admin.updateSkill(id, req);
    }

    @DeleteMapping("/skills/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSkill(@PathVariable UUID id) {
        admin.deleteSkill(id);
    }

    @PostMapping("/skills/{id}/move")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void moveSkill(@PathVariable UUID id, @Valid @RequestBody AdminViews.MoveRequest req) {
        admin.moveSkill(id, req.direction());
    }

    // units

    @PostMapping("/skills/{id}/units")
    public AdminSkill createUnit(@PathVariable UUID id, @Valid @RequestBody AdminViews.UnitRequest req) {
        return admin.createUnit(id, req);
    }

    @PutMapping("/units/{id}")
    public AdminSkill updateUnit(@PathVariable UUID id, @Valid @RequestBody AdminViews.UnitRequest req) {
        return admin.updateUnit(id, req);
    }

    @DeleteMapping("/units/{id}")
    public AdminSkill deleteUnit(@PathVariable UUID id) {
        return admin.deleteUnit(id);
    }

    @PostMapping("/units/{id}/move")
    public AdminSkill moveUnit(@PathVariable UUID id, @Valid @RequestBody AdminViews.MoveRequest req) {
        return admin.moveUnit(id, req.direction());
    }

    // unit quizzes

    @PutMapping("/units/{id}/quiz")
    public AdminSkill quizSettings(@PathVariable UUID id, @Valid @RequestBody AdminViews.QuizSettingsRequest req) {
        return admin.updateQuizSettings(id, req);
    }

    @PostMapping("/units/{id}/quiz/questions")
    public AdminSkill createQuestion(@PathVariable UUID id, @Valid @RequestBody AdminViews.QuestionRequest req) {
        return admin.createQuestion(id, req);
    }

    @PutMapping("/quiz/questions/{id}")
    public AdminSkill updateQuestion(@PathVariable UUID id, @Valid @RequestBody AdminViews.QuestionRequest req) {
        return admin.updateQuestion(id, req);
    }

    @DeleteMapping("/quiz/questions/{id}")
    public AdminSkill deleteQuestion(@PathVariable UUID id) {
        return admin.deleteQuestion(id);
    }

    @PostMapping("/quiz/questions/{id}/move")
    public AdminSkill moveQuestion(@PathVariable UUID id, @Valid @RequestBody AdminViews.MoveRequest req) {
        return admin.moveQuestion(id, req.direction());
    }

    // lessons

    @PostMapping("/units/{id}/lessons")
    public AdminSkill createLesson(@PathVariable UUID id, @Valid @RequestBody AdminViews.LessonRequest req) {
        return admin.createLesson(id, req);
    }

    @PutMapping("/lessons/{id}")
    public AdminSkill updateLesson(@PathVariable UUID id, @Valid @RequestBody AdminViews.LessonRequest req) {
        return admin.updateLesson(id, req);
    }

    @DeleteMapping("/lessons/{id}")
    public AdminSkill deleteLesson(@PathVariable UUID id) {
        return admin.deleteLesson(id);
    }

    @PostMapping("/lessons/{id}/move")
    public AdminSkill moveLesson(@PathVariable UUID id, @Valid @RequestBody AdminViews.MoveRequest req) {
        return admin.moveLesson(id, req.direction());
    }

    // media

    @PostMapping("/lessons/{id}/video")
    public AdminSkill uploadVideo(@PathVariable UUID id, @RequestParam("file") MultipartFile file) {
        return admin.uploadVideo(id, file);
    }

    @DeleteMapping("/lessons/{id}/video")
    public AdminSkill removeVideo(@PathVariable UUID id) {
        return admin.removeVideo(id);
    }

    @PostMapping("/lessons/{id}/resources")
    public AdminSkill uploadResource(@PathVariable UUID id, @RequestParam("file") MultipartFile file,
                                     @RequestParam(value = "title", required = false) String title) {
        return admin.uploadResource(id, title, file);
    }

    @DeleteMapping("/resources/{id}")
    public AdminSkill deleteResource(@PathVariable UUID id) {
        return admin.deleteResource(id);
    }
}
