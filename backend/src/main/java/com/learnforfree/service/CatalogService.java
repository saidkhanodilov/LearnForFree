package com.learnforfree.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.learnforfree.domain.Lesson;
import com.learnforfree.domain.LessonObjective;
import com.learnforfree.domain.LessonProgress;
import com.learnforfree.domain.Objective;
import com.learnforfree.domain.Resource;
import com.learnforfree.domain.Skill;
import com.learnforfree.domain.Unit;
import com.learnforfree.repo.LessonObjectiveRepository;
import com.learnforfree.repo.LessonProgressRepository;
import com.learnforfree.repo.ObjectiveRepository;
import com.learnforfree.repo.LessonRepository;
import com.learnforfree.repo.ResourceRepository;
import com.learnforfree.repo.SkillRepository;
import com.learnforfree.repo.UnitRepository;
import com.learnforfree.security.CurrentUser;

/** What learners see: the skill catalogue, skill outlines and lessons. */
@Service
@Transactional(readOnly = true)
public class CatalogService {

    private static final Duration VIDEO_LINK_TTL = Duration.ofHours(3);
    private static final Duration DOWNLOAD_LINK_TTL = Duration.ofMinutes(10);

    private final SkillRepository skills;
    private final UnitRepository units;
    private final LessonRepository lessons;
    private final ResourceRepository resources;
    private final LessonProgressRepository progress;
    private final StorageClient storage;
    private final QuizService quizzes;
    private final CatalogCache cache;
    private final ObjectiveRepository objectives;
    private final LessonObjectiveRepository tags;

    public CatalogService(SkillRepository skills, UnitRepository units, LessonRepository lessons,
                          ResourceRepository resources, LessonProgressRepository progress, StorageClient storage,
                          QuizService quizzes, CatalogCache cache,
                          ObjectiveRepository objectives, LessonObjectiveRepository tags) {
        this.skills = skills;
        this.units = units;
        this.lessons = lessons;
        this.resources = resources;
        this.progress = progress;
        this.storage = storage;
        this.quizzes = quizzes;
        this.cache = cache;
        this.objectives = objectives;
        this.tags = tags;
    }

    CatalogTree tree(boolean includeUnpublished) {
        return cache.tree(includeUnpublished);
    }

    Set<UUID> completedBy(CurrentUser user) {
        if (!user.signedIn()) return Set.of();
        return progress.findByUserIdOrderByCompletedAtDesc(user.id()).stream()
                .map(LessonProgress::getLessonId)
                .collect(Collectors.toCollection(HashSet::new));
    }

    public List<Views.SkillCard> listSkills(CurrentUser user) {
        CatalogTree tree = tree(false);
        Set<UUID> done = completedBy(user);
        return tree.skills.stream().map(s -> tree.card(s, done)).toList();
    }

    public Views.SkillOutline outline(String slug, CurrentUser user) {
        Skill skill = skills.findBySlug(slug)
                .filter(s -> s.isPublished() || user.admin())
                .orElseThrow(() -> ApiException.notFound("Skill"));
        CatalogTree tree = tree(user.admin());
        Set<UUID> done = completedBy(user);

        List<Views.UnitOutline> unitViews = new ArrayList<>();
        int total = 0, completed = 0;
        UUID next = null;
        var quizStatus = quizzes.summaries(tree.units(skill.getId()), user);
        for (Unit u : tree.units(skill.getId())) {
            List<Views.LessonItem> items = tree.lessons(u.getId()).stream()
                    .map(l -> CatalogTree.item(l, done)).toList();
            int unitDone = (int) items.stream().filter(Views.LessonItem::completed).count();
            for (Views.LessonItem i : items) {
                if (next == null && !i.completed()) next = i.id();
            }
            total += items.size();
            completed += unitDone;
            unitViews.add(new Views.UnitOutline(u.getId(), u.getTitle(), u.getSummary(), unitDone, items,
                    quizStatus.get(u.getId())));
        }
        return new Views.SkillOutline(skill.getId(), skill.getSlug(), skill.getTitle(), skill.getSummary(),
                ContentFormat.markdownToHtml(skill.getDescription()), skill.getLevel(), skill.getAccent(),
                skill.isPublished(), total, completed, next, unitViews,
                objectiveViews(tree, skill.getId(), done));
    }

    public Views.LessonView lesson(UUID lessonId, CurrentUser user) {
        CatalogTree tree = tree(user.admin());
        Lesson lesson = tree.lessonById.get(lessonId);
        if (lesson == null) throw ApiException.notFound("Lesson");
        Unit unit = tree.unitById.get(lesson.getUnitId());
        Skill skill = tree.skillById.get(unit.getSkillId());
        Set<UUID> done = completedBy(user);

        List<Lesson> path = tree.lessonsOfSkill(skill.getId());
        int index = path.indexOf(lesson);
        UUID prev = index > 0 ? path.get(index - 1).getId() : null;
        UUID next = index < path.size() - 1 ? path.get(index + 1).getId() : null;
        int skillDone = (int) path.stream().filter(l -> done.contains(l.getId())).count();
        int unitNumber = tree.units(skill.getId()).indexOf(unit) + 1;

        List<Views.ResourceView> files = resources.findByLessonIdOrderByCreatedAtAsc(lesson.getId()).stream()
                .map(CatalogService::resourceView).toList();

        return new Views.LessonView(lesson.getId(), lesson.getTitle(), lesson.getKind().name(),
                ContentFormat.markdownToHtml(lesson.getBody()), video(lesson), lesson.getDurationSeconds(), files,
                done.contains(lesson.getId()),
                new Views.SkillRef(skill.getSlug(), skill.getTitle(), skill.getAccent()),
                new Views.UnitRef(unit.getId(), unit.getTitle(), unitNumber),
                tree.lessons(unit.getId()).stream().map(l -> CatalogTree.item(l, done)).toList(),
                prev, next, path.size(), skillDone, quizzes.summaries(List.of(unit), user).get(unit.getId()),
                lessonObjectives(tree, skill.getId(), lesson.getId(), done));
    }

    public Views.DownloadLink download(UUID resourceId, CurrentUser user) {
        Resource resource = resources.findById(resourceId).orElseThrow(() -> ApiException.notFound("File"));
        requireVisible(resource.getLessonId(), user);
        return new Views.DownloadLink(storage.signedUrl(resource.getStoragePath(), DOWNLOAD_LINK_TTL,
                resource.getFileName()));
    }

    /** Throws 404 unless the lesson exists in a skill this user may see. */
    void requireVisible(UUID lessonId, CurrentUser user) {
        Lesson lesson = lessons.findById(lessonId).orElseThrow(() -> ApiException.notFound("Lesson"));
        if (user.admin()) return;
        boolean published = units.findById(lesson.getUnitId())
                .flatMap(u -> skills.findById(u.getSkillId()))
                .map(Skill::isPublished)
                .orElse(false);
        if (!published) throw ApiException.notFound("Lesson");
    }

    private Views.VideoView video(Lesson lesson) {
        if (lesson.getVideoStoragePath() != null) {
            return new Views.VideoView("file",
                    storage.signedUrl(lesson.getVideoStoragePath(), VIDEO_LINK_TTL, null), lesson.getVideoMime());
        }
        if (lesson.getVideoUrl() != null) return new Views.VideoView("embed", lesson.getVideoUrl(), null);
        return null;
    }

    /** The course's objectives, each marked achieved or not for this learner. */
    List<Views.ObjectiveView> objectiveViews(CatalogTree tree, UUID skillId, Set<UUID> done) {
        List<Objective> all = objectives.findBySkillIdOrderByPositionAsc(skillId);
        if (all.isEmpty()) return List.of();
        List<UUID> lessonIds = tree.lessonsOfSkill(skillId).stream().map(Lesson::getId).toList();
        Map<UUID, Set<UUID>> lessonsByObjective = new HashMap<>();
        for (Objective o : all) lessonsByObjective.put(o.getId(), new HashSet<>());
        if (!lessonIds.isEmpty()) {
            for (LessonObjective link : tags.findByLessonIdIn(lessonIds)) {
                lessonsByObjective.computeIfAbsent(link.getObjectiveId(), k -> new HashSet<>()).add(link.getLessonId());
            }
        }
        Set<UUID> achieved = Achievements.achieved(lessonsByObjective, done);
        return all.stream().map(o -> new Views.ObjectiveView(o.getId(), o.getText(), achieved.contains(o.getId()))).toList();
    }

    /** The objectives one lesson teaches, with this learner's achievement status. */
    private List<Views.ObjectiveView> lessonObjectives(CatalogTree tree, UUID skillId, UUID lessonId, Set<UUID> done) {
        Set<UUID> tagged = tags.findByLessonIdIn(List.of(lessonId)).stream()
                .map(LessonObjective::getObjectiveId).collect(Collectors.toSet());
        return objectiveViews(tree, skillId, done).stream().filter(v -> tagged.contains(v.id())).toList();
    }

    static Views.ResourceView resourceView(Resource r) {
        return new Views.ResourceView(r.getId(), r.getTitle(), r.getFileName(), r.getMimeType(), r.getSizeBytes());
    }
}
