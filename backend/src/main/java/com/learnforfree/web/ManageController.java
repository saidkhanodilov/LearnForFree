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
import com.learnforfree.service.AdminViews;
import com.learnforfree.service.AdminViews.AdminSkill;
import com.learnforfree.service.ClassReport;
import com.learnforfree.service.ContentFormat;
import com.learnforfree.service.ContentManager;
import com.learnforfree.service.ManageViews;
import com.learnforfree.service.ObjectiveService;
import com.learnforfree.service.PathService;
import com.learnforfree.service.Views;

/**
 * Course authoring for teachers and admins. SecurityConfig lets in managers only (ROLE_ADMIN or ROLE_TEACHER), and
 * ContentManager then checks that a teacher owns the course being changed.
 */
@RestController
@RequestMapping("/api/manage")
public class ManageController {

    private final ContentManager content;
    private final ObjectiveService objectives;
    private final PathService paths;
    private final ClassReport report;

    public ManageController(ContentManager content, ObjectiveService objectives, PathService paths, ClassReport report) {
        this.content = content;
        this.objectives = objectives;
        this.paths = paths;
        this.report = report;
    }

    // ---- overview and class reports ---------------------------------------

    @GetMapping("/overview")
    public ClassReport.ManagerOverview overview(Authentication auth) {
        return report.overview(CurrentUser.from(auth));
    }

    @GetMapping("/skills/{id}/class")
    public ClassReport.CourseReport classReport(@PathVariable UUID id, Authentication auth) {
        return report.forCourse(id, CurrentUser.from(auth));
    }

    // ---- courses ------------------------------------------------------------

    @GetMapping("/skills")
    public List<Views.SkillCard> courses(Authentication auth) {
        return content.listCourses(CurrentUser.from(auth));
    }

    @GetMapping("/skills/{id}")
    public AdminSkill course(@PathVariable UUID id, Authentication auth) {
        return content.skill(id, CurrentUser.from(auth));
    }

    @PostMapping("/skills")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminSkill createCourse(@Valid @RequestBody AdminViews.SkillRequest req, Authentication auth) {
        return content.createSkill(req, CurrentUser.from(auth));
    }

    @PutMapping("/skills/{id}")
    public AdminSkill updateCourse(@PathVariable UUID id, @Valid @RequestBody AdminViews.SkillRequest req,
                                   Authentication auth) {
        return content.updateSkill(id, req, CurrentUser.from(auth));
    }

    @DeleteMapping("/skills/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCourse(@PathVariable UUID id, Authentication auth) {
        content.deleteSkill(id, CurrentUser.from(auth));
    }

    @PostMapping("/skills/{id}/move")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void moveCourse(@PathVariable UUID id, @Valid @RequestBody AdminViews.MoveRequest req, Authentication auth) {
        content.moveSkill(id, req.direction(), CurrentUser.from(auth));
    }

    // ---- units and unit quizzes ---------------------------------------------

    @PostMapping("/skills/{id}/units")
    public AdminSkill createUnit(@PathVariable UUID id, @Valid @RequestBody AdminViews.UnitRequest req, Authentication auth) {
        return content.createUnit(id, req, CurrentUser.from(auth));
    }

    @PutMapping("/units/{id}")
    public AdminSkill updateUnit(@PathVariable UUID id, @Valid @RequestBody AdminViews.UnitRequest req, Authentication auth) {
        return content.updateUnit(id, req, CurrentUser.from(auth));
    }

    @DeleteMapping("/units/{id}")
    public AdminSkill deleteUnit(@PathVariable UUID id, Authentication auth) {
        return content.deleteUnit(id, CurrentUser.from(auth));
    }

    @PostMapping("/units/{id}/move")
    public AdminSkill moveUnit(@PathVariable UUID id, @Valid @RequestBody AdminViews.MoveRequest req, Authentication auth) {
        return content.moveUnit(id, req.direction(), CurrentUser.from(auth));
    }

    @PutMapping("/units/{id}/quiz")
    public AdminSkill quizSettings(@PathVariable UUID id, @Valid @RequestBody AdminViews.QuizSettingsRequest req, Authentication auth) {
        return content.updateQuizSettings(id, req, CurrentUser.from(auth));
    }

    @PostMapping("/units/{id}/quiz/questions")
    public AdminSkill createQuestion(@PathVariable UUID id, @Valid @RequestBody AdminViews.QuestionRequest req, Authentication auth) {
        return content.createQuestion(id, req, CurrentUser.from(auth));
    }

    @PutMapping("/quiz/questions/{id}")
    public AdminSkill updateQuestion(@PathVariable UUID id, @Valid @RequestBody AdminViews.QuestionRequest req, Authentication auth) {
        return content.updateQuestion(id, req, CurrentUser.from(auth));
    }

    @DeleteMapping("/quiz/questions/{id}")
    public AdminSkill deleteQuestion(@PathVariable UUID id, Authentication auth) {
        return content.deleteQuestion(id, CurrentUser.from(auth));
    }

    @PostMapping("/quiz/questions/{id}/move")
    public AdminSkill moveQuestion(@PathVariable UUID id, @Valid @RequestBody AdminViews.MoveRequest req, Authentication auth) {
        return content.moveQuestion(id, req.direction(), CurrentUser.from(auth));
    }

    // ---- lessons ------------------------------------------------------------

    @PostMapping("/units/{id}/lessons")
    public AdminSkill createLesson(@PathVariable UUID id, @Valid @RequestBody AdminViews.LessonRequest req, Authentication auth) {
        return content.createLesson(id, req, CurrentUser.from(auth));
    }

    @PutMapping("/lessons/{id}")
    public AdminSkill updateLesson(@PathVariable UUID id, @Valid @RequestBody AdminViews.LessonRequest req, Authentication auth) {
        return content.updateLesson(id, req, CurrentUser.from(auth));
    }

    @DeleteMapping("/lessons/{id}")
    public AdminSkill deleteLesson(@PathVariable UUID id, Authentication auth) {
        return content.deleteLesson(id, CurrentUser.from(auth));
    }

    @PostMapping("/lessons/{id}/move")
    public AdminSkill moveLesson(@PathVariable UUID id, @Valid @RequestBody AdminViews.MoveRequest req, Authentication auth) {
        return content.moveLesson(id, req.direction(), CurrentUser.from(auth));
    }

    /** Replaces the objectives this lesson teaches. */
    @PutMapping("/lessons/{id}/objectives")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void tagLesson(@PathVariable UUID id, @Valid @RequestBody ManageViews.LessonObjectivesRequest req, Authentication auth) {
        objectives.tagLesson(id, req.objectiveIds(), CurrentUser.from(auth));
    }

    // ---- media --------------------------------------------------------------

    @PostMapping("/lessons/{id}/video")
    public AdminSkill uploadVideo(@PathVariable UUID id, @RequestParam("file") MultipartFile file, Authentication auth) {
        return content.uploadVideo(id, file, CurrentUser.from(auth));
    }

    @DeleteMapping("/lessons/{id}/video")
    public AdminSkill removeVideo(@PathVariable UUID id, Authentication auth) {
        return content.removeVideo(id, CurrentUser.from(auth));
    }

    @PostMapping("/lessons/{id}/resources")
    public AdminSkill uploadResource(@PathVariable UUID id, @RequestParam("file") MultipartFile file,
                                     @RequestParam(value = "title", required = false) String title, Authentication auth) {
        return content.uploadResource(id, title, file, CurrentUser.from(auth));
    }

    @DeleteMapping("/resources/{id}")
    public AdminSkill deleteResource(@PathVariable UUID id, Authentication auth) {
        return content.deleteResource(id, CurrentUser.from(auth));
    }

    // ---- learning objectives ------------------------------------------------

    @GetMapping("/skills/{id}/objectives")
    public List<ManageViews.ObjectiveAdmin> listObjectives(@PathVariable UUID id, Authentication auth) {
        return objectives.list(id, CurrentUser.from(auth));
    }

    @PostMapping("/skills/{id}/objectives")
    @ResponseStatus(HttpStatus.CREATED)
    public List<ManageViews.ObjectiveAdmin> createObjective(@PathVariable UUID id,
                                                            @Valid @RequestBody ManageViews.ObjectiveRequest req,
                                                            Authentication auth) {
        return objectives.create(id, req.text(), CurrentUser.from(auth));
    }

    @PutMapping("/objectives/{id}")
    public List<ManageViews.ObjectiveAdmin> updateObjective(@PathVariable UUID id,
                                                            @Valid @RequestBody ManageViews.ObjectiveRequest req,
                                                            Authentication auth) {
        return objectives.update(id, req.text(), CurrentUser.from(auth));
    }

    @DeleteMapping("/objectives/{id}")
    public List<ManageViews.ObjectiveAdmin> deleteObjective(@PathVariable UUID id, Authentication auth) {
        return objectives.delete(id, CurrentUser.from(auth));
    }

    @PostMapping("/objectives/{id}/move")
    public List<ManageViews.ObjectiveAdmin> moveObjective(@PathVariable UUID id,
                                                          @Valid @RequestBody AdminViews.MoveRequest req,
                                                          Authentication auth) {
        return objectives.move(id, req.direction(), CurrentUser.from(auth));
    }

    // ---- learning paths -----------------------------------------------------

    @GetMapping("/paths")
    public List<ManageViews.PathAdmin> listPaths(Authentication auth) {
        return paths.listManaged(CurrentUser.from(auth));
    }

    @PostMapping("/paths")
    @ResponseStatus(HttpStatus.CREATED)
    public ManageViews.PathAdmin createPath(@Valid @RequestBody ManageViews.PathRequest req, Authentication auth) {
        return paths.create(req, CurrentUser.from(auth));
    }

    @PutMapping("/paths/{id}")
    public ManageViews.PathAdmin updatePath(@PathVariable UUID id, @Valid @RequestBody ManageViews.PathRequest req,
                                            Authentication auth) {
        return paths.update(id, req, CurrentUser.from(auth));
    }

    @PutMapping("/paths/{id}/courses")
    public ManageViews.PathAdmin setPathCourses(@PathVariable UUID id,
                                                @Valid @RequestBody ManageViews.PathCoursesRequest req,
                                                Authentication auth) {
        return paths.setCourses(id, req.skillIds(), CurrentUser.from(auth));
    }

    @DeleteMapping("/paths/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePath(@PathVariable UUID id, Authentication auth) {
        paths.delete(id, CurrentUser.from(auth));
    }

    // ---- markdown preview ----------------------------------------------------

    /** Renders a lesson's Markdown the same way learners will see it, with raw HTML escaped. */
    @PostMapping("/preview")
    public ManageViews.PreviewView preview(@Valid @RequestBody ManageViews.PreviewRequest req) {
        return new ManageViews.PreviewView(ContentFormat.markdownToHtml(req.markdown() == null ? "" : req.markdown()));
    }
}
