package com.learnforfree.web;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.learnforfree.config.AppProperties;
import com.learnforfree.domain.Profile;
import com.learnforfree.security.CurrentUser;
import com.learnforfree.service.AnnouncementService;
import com.learnforfree.service.CatalogService;
import com.learnforfree.service.ProfileService;
import com.learnforfree.service.ProgressService;
import com.learnforfree.service.PathService;
import com.learnforfree.service.QuizService;
import com.learnforfree.service.ReminderService;
import com.learnforfree.service.TimeZones;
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
    private final ReminderService reminders;
    private final PathService paths;
    private final AnnouncementService announcements;

    public PublicController(CatalogService catalog, ProgressService progress, ProfileService profiles,
                            AppProperties props, QuizService quizzes, ReminderService reminders,
                            PathService paths, AnnouncementService announcements) {
        this.paths = paths;
        this.announcements = announcements;
        this.catalog = catalog;
        this.progress = progress;
        this.profiles = profiles;
        this.props = props;
        this.quizzes = quizzes;
        this.reminders = reminders;
    }

    /**
     * Public settings for the browser. The Supabase publishable key and the VAPID
     * public key are designed to be public. The VAPID key is null when reminders are off.
     */
    @GetMapping("/config")
    public Map<String, String> config() {
        Map<String, String> config = new HashMap<>();
        config.put("supabaseUrl", props.supabase().baseUrl());
        config.put("supabaseKey", props.supabase().publishableKey());
        config.put("vapidPublicKey", props.push() != null && props.push().enabled() ? props.push().vapidPublicKey() : null);
        return config;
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

    /** The header and the reminder settings. tz is the browser's IANA zone, e.g. Asia/Tashkent. */
    @GetMapping("/me/summary")
    public Views.Summary summary(@RequestParam(required = false) String tz, Authentication auth) {
        return progress.summary(CurrentUser.from(auth), TimeZones.parseOrUtc(tz));
    }

    @GetMapping("/me/dashboard")
    public Views.Dashboard dashboard(@RequestParam(required = false) String tz, Authentication auth) {
        return progress.dashboard(CurrentUser.from(auth), TimeZones.parseOrUtc(tz));
    }

    public record ReminderRequest(@NotNull Boolean enabled,
                                  @Min(0) @Max(23) int hour,
                                  @Size(max = 64) String timeZone) {
    }

    @PutMapping("/me/reminders")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateReminders(@Valid @RequestBody ReminderRequest req, Authentication auth) {
        reminders.savePreferences(CurrentUser.from(auth).id(), req.enabled(), req.hour(), req.timeZone());
    }

    public record SubscribeRequest(@NotBlank @Size(max = 2048) String endpoint,
                                   @NotNull Keys keys) {
        public record Keys(@NotBlank @Size(max = 256) String p256dh, @NotBlank @Size(max = 256) String auth) {
        }
    }

    @PostMapping("/me/push-subscriptions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void subscribe(@Valid @RequestBody SubscribeRequest req, Authentication auth) {
        reminders.subscribe(CurrentUser.from(auth).id(), req.endpoint(), req.keys().p256dh(), req.keys().auth());
    }

    public record UnsubscribeRequest(@NotBlank @Size(max = 2048) String endpoint) {
    }

    /** A POST rather than a DELETE, so the device address is sent in the body and never in a URL. */
    @PostMapping("/me/push-subscriptions/remove")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsubscribe(@Valid @RequestBody UnsubscribeRequest req, Authentication auth) {
        reminders.unsubscribe(CurrentUser.from(auth).id(), req.endpoint());
    }

    /** Sends a test message to this learner's devices and reports how many accepted it. */
    @PostMapping("/me/push-subscriptions/test")
    public Map<String, Integer> testPush(Authentication auth) {
        return Map.of("delivered", reminders.sendTest(CurrentUser.from(auth).id()));
    }

    @GetMapping("/paths")
    public List<Views.PathCard> learningPaths(Authentication auth) {
        return paths.listPublished(CurrentUser.from(auth));
    }

    @GetMapping("/paths/{slug}")
    public Views.PathDetail learningPath(@PathVariable String slug, Authentication auth) {
        return paths.detail(slug, CurrentUser.from(auth));
    }

    @GetMapping("/me/announcements")
    public Views.AnnouncementFeed announcements(Authentication auth) {
        return announcements.feed(CurrentUser.from(auth));
    }

    /** Marks everything as read. Called when the learner opens the announcements list. */
    @PostMapping("/me/announcements/seen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void announcementsSeen(Authentication auth) {
        announcements.markSeen(CurrentUser.from(auth));
    }

    /** Lets the browser double-check a session; returns 401 if the token is not valid. */
    @PostMapping("/session/check")
    public Map<String, Boolean> check(Authentication auth) {
        CurrentUser me = CurrentUser.from(auth);
        return Map.of("admin", me.admin(), "teacher", me.teacher());
    }
}
