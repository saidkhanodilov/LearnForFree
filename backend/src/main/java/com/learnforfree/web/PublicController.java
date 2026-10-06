package com.learnforfree.web;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.learnforfree.config.AppProperties;
import com.learnforfree.domain.Profile;
import com.learnforfree.security.CurrentUser;
import com.learnforfree.service.CatalogService;
import com.learnforfree.service.ProfileService;
import com.learnforfree.service.ProgressService;
import com.learnforfree.service.QuizService;
import com.learnforfree.service.Views;

/** Endpoints for visitors and learners. */
@RestController
@RequestMapping("/api")
public class PublicController {

    private final CatalogService catalog;
    private final ProgressService progress;
    private final ProfileService profiles;
    private final AppProperties props;
    private final QuizService quizzes;

    public PublicController(CatalogService catalog, ProgressService progress, ProfileService profiles,
                            AppProperties props, QuizService quizzes) {
        this.catalog = catalog;
        this.progress = progress;
        this.profiles = profiles;
        this.props = props;
        this.quizzes = quizzes;
    }

    /** Public Supabase settings for the browser. The publishable key is designed to be public. */
    @GetMapping("/config")
    public Map<String, String> config() {
        return Map.of("supabaseUrl", props.supabase().baseUrl(),
                "supabaseKey", props.supabase().publishableKey());
    }

    @GetMapping("/skills")
    public List<Views.SkillCard> skills(Authentication auth) {
        return catalog.listSkills(CurrentUser.from(auth));
    }

    @GetMapping("/skills/{slug}")
    public Views.SkillOutline skill(@PathVariable String slug, Authentication auth) {
        return catalog.outline(slug, CurrentUser.from(auth));
    }

    @GetMapping("/lessons/{id}")
    public Views.LessonView lesson(@PathVariable UUID id, Authentication auth) {
        return catalog.lesson(id, CurrentUser.from(auth));
    }

    public record CompletionRequest(@NotNull Boolean completed) {
    }

    @PutMapping("/lessons/{id}/completion")
    public ResponseEntity<Void> complete(@PathVariable UUID id, @Valid @RequestBody CompletionRequest req,
                                         Authentication auth) {
        progress.setCompleted(id, CurrentUser.from(auth), req.completed());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/units/{id}/quiz")
    public Views.QuizView quiz(@PathVariable UUID id, Authentication auth) {
        return quizzes.quiz(id, CurrentUser.from(auth));
    }

    /** answers: question id -> chosen option index. Unanswered questions count as wrong. */
    public record QuizSubmission(@NotNull @Size(max = 200) Map<UUID, Integer> answers) {
    }

    @PostMapping("/units/{id}/quiz/attempts")
    public Views.QuizResult submitQuiz(@PathVariable UUID id, @Valid @RequestBody QuizSubmission req,
                                       Authentication auth) {
        return quizzes.submit(id, req.answers(), CurrentUser.from(auth));
    }

    @GetMapping("/resources/{id}/download")
    public Views.DownloadLink download(@PathVariable UUID id, Authentication auth) {
        return catalog.download(id, CurrentUser.from(auth));
    }

    @GetMapping("/me")
    public Views.Me me(Authentication auth) {
        Profile p = profiles.get(CurrentUser.from(auth).id());
        return new Views.Me(p.getId(), p.getEmail(), p.getFullName(), p.getRole(), p.getCreatedAt());
    }

    public record NameRequest(@NotNull @Size(max = 80) String fullName) {
    }

    @PutMapping("/me")
    public Views.Me updateMe(@Valid @RequestBody NameRequest req, Authentication auth) {
        Profile p = profiles.updateName(CurrentUser.from(auth).id(), req.fullName());
        return new Views.Me(p.getId(), p.getEmail(), p.getFullName(), p.getRole(), p.getCreatedAt());
    }

    @GetMapping("/me/dashboard")
    public Views.Dashboard dashboard(Authentication auth) {
        return progress.dashboard(CurrentUser.from(auth));
    }

    /** Lets the browser double-check a session; returns 401 if the token is not valid. */
    @PostMapping("/session/check")
    public Map<String, Boolean> check(Authentication auth) {
        return Map.of("admin", CurrentUser.from(auth).admin());
    }
}
