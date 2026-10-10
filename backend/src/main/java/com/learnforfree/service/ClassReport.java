package com.learnforfree.service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.learnforfree.domain.Lesson;
import com.learnforfree.domain.LessonObjective;
import com.learnforfree.domain.LessonProgress;
import com.learnforfree.domain.Objective;
import com.learnforfree.domain.Profile;
import com.learnforfree.domain.Skill;
import com.learnforfree.domain.Unit;
import com.learnforfree.repo.LessonObjectiveRepository;
import com.learnforfree.repo.LessonProgressRepository;
import com.learnforfree.repo.LessonRepository;
import com.learnforfree.repo.ObjectiveRepository;
import com.learnforfree.repo.ProfileRepository;
import com.learnforfree.repo.SkillRepository;
import com.learnforfree.repo.UnitRepository;
import com.learnforfree.security.CurrentUser;

/**
 * The teacher's view of learners: who is studying a course, how far they are, and which objectives they have
 * achieved. Also the teacher's overview across all their courses.
 */
@Service
public class ClassReport {

    private static final int DAYS = 14;

    public record CourseRef(UUID id, String slug, String title, boolean published) {
    }

    /** One objective with the share of learners who have achieved it. */
    public record ObjectiveStat(UUID id, String text, int learnersAchieved, int percent, int lessonsLinked) {
    }

    /** One learner in a class. Teachers see names, not email addresses: contact details stay private. */
    public record LearnerRow(UUID id, String name, int completedLessons, int totalLessons, int percent,
                             int objectivesAchieved, int objectivesTotal) {
    }

    public record CourseReport(CourseRef course, int lessonCount, int learnerCount, List<ObjectiveStat> objectives,
                               List<LearnerRow> learners) {
    }

    public record CourseSummary(UUID id, String slug, String title, boolean published, String accent, int lessonCount,
                                int learnerCount, int averagePercent) {
    }

    public record DayCount(LocalDate day, long count) {
    }

    public record ManagerOverview(int courseCount, int learnerCount, int averagePercent, long completionsLast14Days,
                                  List<CourseSummary> courses, List<DayCount> completionsByDay) {
    }

    private final ContentManager content;
    private final SkillRepository skills;
    private final UnitRepository units;
    private final LessonRepository lessons;
    private final ObjectiveRepository objectives;
    private final LessonObjectiveRepository tags;
    private final LessonProgressRepository progress;
    private final ProfileRepository profiles;

    public ClassReport(ContentManager content, SkillRepository skills, UnitRepository units, LessonRepository lessons,
                       ObjectiveRepository objectives, LessonObjectiveRepository tags,
                       LessonProgressRepository progress, ProfileRepository profiles) {
        this.content = content;
        this.skills = skills;
        this.units = units;
        this.lessons = lessons;
        this.objectives = objectives;
        this.tags = tags;
        this.progress = progress;
        this.profiles = profiles;
    }

    /** Learners in one course. The teacher must own the course (admins see any). */
    @Transactional(readOnly = true)
    public CourseReport forCourse(UUID skillId, CurrentUser user) {
        Skill skill = content.requireSkill(skillId, user);
        List<Lesson> lessonList = lessonsOf(List.of(skill.getId()));
        List<UUID> lessonIds = lessonList.stream().map(Lesson::getId).toList();
        List<Objective> objectiveList = objectives.findBySkillIdOrderByPositionAsc(skillId);

        Map<UUID, Set<UUID>> lessonsByObjective = new HashMap<>();
        for (Objective o : objectiveList) lessonsByObjective.put(o.getId(), new HashSet<>());
        for (LessonObjective link : linksFor(lessonIds)) {
            lessonsByObjective.computeIfAbsent(link.getObjectiveId(), k -> new HashSet<>()).add(link.getLessonId());
        }

        Map<UUID, Set<UUID>> completedByLearner = new HashMap<>();
        for (LessonProgress row : progressFor(lessonIds)) {
            completedByLearner.computeIfAbsent(row.getUserId(), k -> new HashSet<>()).add(row.getLessonId());
        }
        Map<UUID, Profile> people = profilesOf(completedByLearner.keySet());

        Map<UUID, Integer> achievedBy = new HashMap<>();
        List<LearnerRow> rows = new ArrayList<>();
        for (Map.Entry<UUID, Set<UUID>> learner : completedByLearner.entrySet()) {
            Set<UUID> achieved = Achievements.achieved(lessonsByObjective, learner.getValue());
            for (UUID objectiveId : achieved) achievedBy.merge(objectiveId, 1, Integer::sum);
            Profile p = people.get(learner.getKey());
            int completed = learner.getValue().size();
            rows.add(new LearnerRow(learner.getKey(), p == null ? "" : p.getFullName(),
                    completed, lessonList.size(), Achievements.percent(completed, lessonList.size()),
                    achieved.size(), objectiveList.size()));
        }
        rows.sort(Comparator.comparingInt(LearnerRow::percent).reversed().thenComparing(LearnerRow::name));

        int learnerCount = rows.size();
        List<ObjectiveStat> stats = objectiveList.stream().map(o -> new ObjectiveStat(o.getId(), o.getText(),
                achievedBy.getOrDefault(o.getId(), 0), Achievements.percent(achievedBy.getOrDefault(o.getId(), 0), learnerCount),
                lessonsByObjective.getOrDefault(o.getId(), Set.of()).size())).toList();

        return new CourseReport(new CourseRef(skill.getId(), skill.getSlug(), skill.getTitle(), skill.isPublished()),
                lessonList.size(), learnerCount, stats, rows);
    }

    /** The teacher's (or, for admins, everyone's) courses, learners and recent activity. */
    @Transactional(readOnly = true)
    public ManagerOverview overview(CurrentUser user) {
        ContentManager.requireManager(user);
        List<Skill> mine = user.admin()
                ? skills.findAll()
                : skills.findByOwnerIdOrderByPositionAscCreatedAtAsc(user.id());
        List<UUID> skillIds = mine.stream().map(Skill::getId).toList();
        List<Lesson> allLessons = lessonsOf(skillIds);
        Map<UUID, UUID> skillOfLesson = new HashMap<>();
        Map<UUID, Unit> unitById = units.findBySkillIdInOrderByPositionAsc(skillIds).stream()
                .collect(Collectors.toMap(Unit::getId, u -> u));
        for (Lesson l : allLessons) {
            Unit u = unitById.get(l.getUnitId());
            if (u != null) skillOfLesson.put(l.getId(), u.getSkillId());
        }
        List<LessonProgress> rows = progressFor(allLessons.stream().map(Lesson::getId).toList());

        Map<UUID, Set<UUID>> learnersBySkill = new HashMap<>();
        Map<UUID, Long> completionsBySkill = new HashMap<>();
        Set<UUID> everyone = new HashSet<>();
        Map<LocalDate, Long> perDay = new HashMap<>();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate since = today.minusDays(DAYS - 1L);
        long recent = 0;
        for (LessonProgress row : rows) {
            UUID skillId = skillOfLesson.get(row.getLessonId());
            if (skillId == null) continue;
            learnersBySkill.computeIfAbsent(skillId, k -> new HashSet<>()).add(row.getUserId());
            completionsBySkill.merge(skillId, 1L, Long::sum);
            everyone.add(row.getUserId());
            LocalDate day = row.getCompletedAt().atZone(ZoneOffset.UTC).toLocalDate();
            if (!day.isBefore(since)) {
                perDay.merge(day, 1L, Long::sum);
                recent++;
            }
        }

        List<CourseSummary> summaries = new ArrayList<>();
        for (Skill s : mine) {
            int lessonCount = (int) allLessons.stream().filter(l -> s.getId().equals(skillOfLesson.get(l.getId()))).count();
            int learners = learnersBySkill.getOrDefault(s.getId(), Set.of()).size();
            long completions = completionsBySkill.getOrDefault(s.getId(), 0L);
            int average = (learners == 0 || lessonCount == 0) ? 0
                    : Achievements.percent((int) completions, learners * lessonCount);
            summaries.add(new CourseSummary(s.getId(), s.getSlug(), s.getTitle(), s.isPublished(), s.getAccent(),
                    lessonCount, learners, average));
        }
        int averageAll = summaries.isEmpty() ? 0
                : (int) Math.round(summaries.stream().mapToInt(CourseSummary::averagePercent).average().orElse(0));

        List<DayCount> days = new ArrayList<>();
        for (int i = DAYS - 1; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            days.add(new DayCount(day, perDay.getOrDefault(day, 0L)));
        }
        return new ManagerOverview(mine.size(), everyone.size(), averageAll, recent, summaries, days);
    }

    // ---- helpers ----------------------------------------------------------------

    private List<Lesson> lessonsOf(List<UUID> skillIds) {
        if (skillIds.isEmpty()) return List.of();
        List<UUID> unitIds = units.findBySkillIdInOrderByPositionAsc(skillIds).stream().map(Unit::getId).toList();
        if (unitIds.isEmpty()) return List.of();
        return lessons.findByUnitIdInOrderByPositionAsc(unitIds);
    }

    private List<LessonObjective> linksFor(List<UUID> lessonIds) {
        return lessonIds.isEmpty() ? List.of() : tags.findByLessonIdIn(lessonIds);
    }

    private List<LessonProgress> progressFor(List<UUID> lessonIds) {
        return lessonIds.isEmpty() ? List.of() : progress.findByLessonIdIn(lessonIds);
    }

    private Map<UUID, Profile> profilesOf(Set<UUID> ids) {
        if (ids.isEmpty()) return Map.of();
        return profiles.findAllById(ids).stream().collect(Collectors.toMap(Profile::getId, p -> p));
    }
}
