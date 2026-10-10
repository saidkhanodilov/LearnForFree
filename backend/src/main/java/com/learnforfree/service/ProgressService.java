package com.learnforfree.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.learnforfree.domain.Lesson;
import com.learnforfree.domain.LessonProgress;
import com.learnforfree.domain.Profile;
import com.learnforfree.domain.QuizAttempt;
import com.learnforfree.domain.Skill;
import com.learnforfree.repo.LessonProgressRepository;
import com.learnforfree.security.CurrentUser;

/** Lesson completion, the learner dashboard and the game layer (streaks, XP, today's goal). */
@Service
public class ProgressService {

    /**
     * A learner's activity, computed in their own time zone. The dashboard, the
     * header chips and the reminders all read this, so their numbers always agree.
     */
    public record Pulse(Set<LocalDate> activeDays, int lessonsCompleted, int lessonsToday, int passedQuizzes,
                        int streak, int xp) {
    }

    private final LessonProgressRepository progress;
    private final CatalogService catalog;
    private final ProfileService profiles;
    private final QuizService quizzes;
    private final ReminderService reminders;
    private final PathService paths;

    public ProgressService(LessonProgressRepository progress, CatalogService catalog, ProfileService profiles,
                           QuizService quizzes, ReminderService reminders, PathService paths) {
        this.paths = paths;
        this.progress = progress;
        this.catalog = catalog;
        this.profiles = profiles;
        this.quizzes = quizzes;
        this.reminders = reminders;
    }

    @Transactional
    public void setCompleted(UUID lessonId, CurrentUser user, boolean completed) {
        catalog.requireVisible(lessonId, user);
        LessonProgress.Key key = new LessonProgress.Key(user.id(), lessonId);
        if (completed && !progress.existsById(key)) {
            progress.save(new LessonProgress(user.id(), lessonId));
        } else if (!completed) {
            progress.deleteById(key);
        }
    }

    /** What the app shell needs on every page: header chips, admin link and reminder state. */
    @Transactional(readOnly = true)
    public Views.Summary summary(CurrentUser user, ZoneId zone) {
        Profile p = profiles.get(user.id());
        Pulse pulse = pulse(user.id(), zone);
        return new Views.Summary(p.getFullName(), user.admin(), pulse.streak(), pulse.xp(), pulse.lessonsToday(),
                Gamification.DAILY_GOAL, reminders.status(user.id()), user.teacher());
    }

    /** Recent activity for one learner, computed in their time zone. */
    @Transactional(readOnly = true)
    public Pulse pulse(UUID userId, ZoneId zone) {
        return pulseFrom(progress.findByUserIdOrderByCompletedAtDesc(userId), quizzes.passedAttempts(userId), zone);
    }

    private static Pulse pulseFrom(List<LessonProgress> history, List<QuizAttempt> passed, ZoneId zone) {
        LocalDate today = LocalDate.now(zone);
        Set<LocalDate> days = new HashSet<>();
        int lessonsToday = 0;
        for (LessonProgress completion : history) {
            LocalDate day = completion.getCompletedAt().atZone(zone).toLocalDate();
            days.add(day);
            if (day.equals(today)) lessonsToday++;
        }
        for (QuizAttempt attempt : passed) {
            days.add(attempt.getCreatedAt().atZone(zone).toLocalDate());
        }
        int passedUnits = (int) passed.stream().map(QuizAttempt::getUnitId).distinct().count();
        return new Pulse(days, history.size(), lessonsToday, passedUnits,
                Gamification.streak(days, today), Gamification.xp(history.size(), passedUnits));
    }

    @Transactional(readOnly = true)
    public Views.Dashboard dashboard(CurrentUser user) {
        return dashboard(user, ZoneOffset.UTC);
    }

    @Transactional(readOnly = true)
    public Views.Dashboard dashboard(CurrentUser user, ZoneId zone) {
        Profile p = profiles.get(user.id());
        CatalogTree tree = catalog.tree(false);
        List<LessonProgress> history = progress.findByUserIdOrderByCompletedAtDesc(user.id()).stream()
                .filter(h -> tree.lessonById.containsKey(h.getLessonId()))
                .toList();
        Pulse pulse = pulseFrom(history, quizzes.passedAttempts(user.id()), zone);
        Set<UUID> done = history.stream().map(LessonProgress::getLessonId).collect(Collectors.toSet());

        List<Views.ContinueItem> continuing = new ArrayList<>();
        List<Views.SkillCard> explore = new ArrayList<>();
        int skillsCompleted = 0;
        for (Skill s : tree.skills) {
            List<Lesson> path = tree.lessonsOfSkill(s.getId());
            int doneHere = (int) path.stream().filter(l -> done.contains(l.getId())).count();
            if (doneHere == 0) {
                if (!path.isEmpty()) explore.add(tree.card(s, done));
                continue;
            }
            Lesson next = path.stream().filter(l -> !done.contains(l.getId())).findFirst().orElse(null);
            if (next == null) skillsCompleted++;
            continuing.add(new Views.ContinueItem(s.getSlug(), s.getTitle(), s.getAccent(), doneHere, path.size(),
                    next == null ? null : next.getId(), next == null ? null : next.getTitle()));
        }

        // Most recently studied skills first.
        List<String> recentOrder = history.stream()
                .map(h -> tree.skillOfLesson(tree.lessonById.get(h.getLessonId())).getSlug())
                .distinct().toList();
        continuing.sort((a, b) -> Integer.compare(recentOrder.indexOf(a.slug()), recentOrder.indexOf(b.slug())));

        List<Views.RecentItem> recent = history.stream().limit(6).map(h -> {
            Lesson l = tree.lessonById.get(h.getLessonId());
            Skill s = tree.skillOfLesson(l);
            return new Views.RecentItem(l.getId(), l.getTitle(), s.getTitle(), s.getSlug(), h.getCompletedAt());
        }).toList();

        int seconds = done.stream().map(tree.lessonById::get)
                .mapToInt(l -> l.getDurationSeconds() == null ? 0 : l.getDurationSeconds()).sum();

        return new Views.Dashboard(
                new Views.Me(p.getId(), p.getEmail(), p.getFullName(), p.getRole(), p.getCreatedAt()),
                new Views.Stats(done.size(), continuing.size(), skillsCompleted, Math.round(seconds / 60f),
                        pulse.passedQuizzes(), pulse.streak(), pulse.xp(), pulse.lessonsToday(),
                        Gamification.DAILY_GOAL),
                continuing, recent, explore.stream().limit(6).toList(), paths.inProgress(user));
    }
}
