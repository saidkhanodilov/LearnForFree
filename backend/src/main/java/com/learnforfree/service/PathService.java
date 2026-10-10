package com.learnforfree.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.learnforfree.domain.Lesson;
import com.learnforfree.domain.LearningPath;
import com.learnforfree.domain.LearningPathCourse;
import com.learnforfree.domain.LessonProgress;
import com.learnforfree.domain.Skill;
import com.learnforfree.repo.LearningPathCourseRepository;
import com.learnforfree.repo.LearningPathRepository;
import com.learnforfree.repo.LessonProgressRepository;
import com.learnforfree.repo.LessonRepository;
import com.learnforfree.repo.SkillRepository;
import com.learnforfree.repo.UnitRepository;
import com.learnforfree.security.CurrentUser;

/**
 * Learning paths: an ordered journey through several courses. Learners see progress across the whole path.
 * Teachers build paths from their own courses; admins may build paths from any course.
 */
@Service
public class PathService {

    /** How many paths the dashboard shows as "in progress". */
    private static final int DASHBOARD_PATHS = 3;
    private static final int MAX_COURSES_PER_PATH = 100;

    private final LearningPathRepository paths;
    private final LearningPathCourseRepository links;
    private final SkillRepository skills;
    private final UnitRepository units;
    private final LessonRepository lessons;
    private final LessonProgressRepository progress;
    private final ContentManager content;

    public PathService(LearningPathRepository paths, LearningPathCourseRepository links, SkillRepository skills,
                       UnitRepository units, LessonRepository lessons, LessonProgressRepository progress,
                       ContentManager content) {
        this.paths = paths;
        this.links = links;
        this.skills = skills;
        this.units = units;
        this.lessons = lessons;
        this.progress = progress;
        this.content = content;
    }

    // ---- learner views --------------------------------------------------------

    /** Published paths with the learner's progress through each one. */
    @Transactional(readOnly = true)
    public List<Views.PathCard> listPublished(CurrentUser user) {
        CatalogTree tree = CatalogTree.load(skills, units, lessons, false);
        Set<UUID> done = completed(user);
        return paths.findAllByPublishedTrueOrderByPositionAscCreatedAtAsc().stream()
                .map(p -> card(p, tree, done)).toList();
    }

    /** The paths a learner has started, for the dashboard. Empty for visitors. */
    @Transactional(readOnly = true)
    public List<Views.PathCard> inProgress(CurrentUser user) {
        if (!user.signedIn()) return List.of();
        CatalogTree tree = CatalogTree.load(skills, units, lessons, false);
        Set<UUID> done = completed(user);
        return paths.findAllByPublishedTrueOrderByPositionAscCreatedAtAsc().stream()
                .map(p -> card(p, tree, done))
                .filter(c -> c.completedLessons() > 0)
                .limit(DASHBOARD_PATHS)
                .toList();
    }

    /** One published path, course by course, with the next course to study. */
    @Transactional(readOnly = true)
    public Views.PathDetail detail(String slug, CurrentUser user) {
        LearningPath p = paths.findBySlug(slug).filter(LearningPath::isPublished)
                .orElseThrow(() -> ApiException.notFound("Learning path"));
        CatalogTree tree = CatalogTree.load(skills, units, lessons, false);
        Set<UUID> done = completed(user);

        List<Views.PathCourse> courses = new ArrayList<>();
        int totalAll = 0;
        int doneAll = 0;
        String nextCourse = null;
        for (UUID skillId : visibleCourseIds(p, tree)) {
            Skill s = tree.skillById.get(skillId);
            List<Lesson> ls = tree.lessonsOfSkill(skillId);
            int total = ls.size();
            int finished = (int) ls.stream().filter(l -> done.contains(l.getId())).count();
            boolean courseDone = total > 0 && finished == total;
            if (nextCourse == null && !courseDone) nextCourse = s.getSlug();
            courses.add(new Views.PathCourse(s.getSlug(), s.getTitle(), s.getAccent(), s.getSummary(), finished,
                    total, Achievements.percent(finished, total), courseDone));
            totalAll += total;
            doneAll += finished;
        }
        return new Views.PathDetail(p.getSlug(), p.getTitle(), p.getSummary(), doneAll, totalAll,
                Achievements.percent(doneAll, totalAll), nextCourse, courses);
    }

    // ---- authoring (admins and the path's teacher) ---------------------------

    @Transactional(readOnly = true)
    public List<ManageViews.PathAdmin> listManaged(CurrentUser user) {
        ContentManager.requireManager(user);
        List<LearningPath> list = user.admin()
                ? paths.findAllByOrderByPositionAscCreatedAtAsc()
                : paths.findAllByOwnerIdOrderByPositionAscCreatedAtAsc(user.id());
        return list.stream().map(this::adminView).toList();
    }

    @Transactional
    public ManageViews.PathAdmin create(ManageViews.PathRequest req, CurrentUser user) {
        ContentManager.requireManager(user);
        LearningPath p = new LearningPath();
        p.setTitle(req.title().strip());
        p.setSummary(req.summary() == null ? "" : req.summary().strip());
        p.setPublished(req.published());
        p.setSlug(uniqueSlug(req.title()));
        p.setOwnerId(user.id());
        p.setPosition(paths.maxPosition() + 1);
        paths.save(p);
        return adminView(p);
    }

    @Transactional
    public ManageViews.PathAdmin update(UUID id, ManageViews.PathRequest req, CurrentUser user) {
        LearningPath p = findManaged(id, user);
        p.setTitle(req.title().strip());
        p.setSummary(req.summary() == null ? "" : req.summary().strip());
        p.setPublished(req.published());
        return adminView(p);
    }

    /**
     * Replaces the path's course list, in the order given. A teacher may include only courses they own: each
     * course goes through ContentManager, which refuses anything else.
     */
    @Transactional
    public ManageViews.PathAdmin setCourses(UUID id, List<UUID> skillIds, CurrentUser user) {
        LearningPath p = findManaged(id, user);
        if (skillIds.size() > MAX_COURSES_PER_PATH) throw ApiException.badRequest("Too many courses in one path");
        List<UUID> distinct = skillIds.stream().distinct().toList();
        for (UUID skillId : distinct) content.requireSkill(skillId, user);

        links.deleteByPathId(p.getId());
        links.flush(); // delete before insert, so re-adding a course does not clash on the primary key
        List<LearningPathCourse> rows = new ArrayList<>();
        for (int i = 0; i < distinct.size(); i++) rows.add(new LearningPathCourse(p.getId(), distinct.get(i), i));
        links.saveAll(rows);
        return adminView(p);
    }

    @Transactional
    public void delete(UUID id, CurrentUser user) {
        LearningPath p = findManaged(id, user);
        links.deleteByPathId(p.getId());
        paths.delete(p);
    }

    // ---- helpers ----------------------------------------------------------------

    private LearningPath findManaged(UUID id, CurrentUser user) {
        ContentManager.requireManager(user);
        LearningPath p = paths.findById(id).orElseThrow(() -> ApiException.notFound("Learning path"));
        if (!user.admin() && !user.id().equals(p.getOwnerId())) throw ApiException.notFound("Learning path");
        return p;
    }

    /** Courses in path order, keeping only those the viewer can see (published ones for learners). */
    private List<UUID> visibleCourseIds(LearningPath p, CatalogTree tree) {
        return links.findByPathIdOrderByPositionAsc(p.getId()).stream()
                .map(LearningPathCourse::getSkillId)
                .filter(tree.skillById::containsKey)
                .toList();
    }

    private Views.PathCard card(LearningPath p, CatalogTree tree, Set<UUID> done) {
        List<UUID> courses = visibleCourseIds(p, tree);
        int total = 0;
        int finished = 0;
        for (UUID skillId : courses) {
            for (Lesson l : tree.lessonsOfSkill(skillId)) {
                total++;
                if (done.contains(l.getId())) finished++;
            }
        }
        return new Views.PathCard(p.getSlug(), p.getTitle(), p.getSummary(), courses.size(), finished, total,
                Achievements.percent(finished, total));
    }

    private ManageViews.PathAdmin adminView(LearningPath p) {
        List<UUID> ids = links.findByPathIdOrderByPositionAsc(p.getId()).stream()
                .map(LearningPathCourse::getSkillId).toList();
        var byId = skills.findAllById(ids).stream().collect(Collectors.toMap(Skill::getId, s -> s));
        List<ManageViews.PathCourseAdmin> courses = ids.stream().filter(byId::containsKey)
                .map(id -> new ManageViews.PathCourseAdmin(id, byId.get(id).getSlug(), byId.get(id).getTitle(),
                        byId.get(id).isPublished()))
                .toList();
        return new ManageViews.PathAdmin(p.getId(), p.getSlug(), p.getTitle(), p.getSummary(), p.isPublished(), courses);
    }

    private Set<UUID> completed(CurrentUser user) {
        if (!user.signedIn()) return Set.of();
        return progress.findByUserIdOrderByCompletedAtDesc(user.id()).stream()
                .map(LessonProgress::getLessonId).collect(Collectors.toSet());
    }

    /** A URL-safe slug from the title, made unique by adding -2, -3 and so on when needed. */
    String uniqueSlug(String title) {
        String base = title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (base.isEmpty()) base = "path";
        if (base.length() > 60) base = base.substring(0, 60).replaceAll("-+$", "");
        String candidate = base;
        int n = 2;
        while (paths.existsBySlug(candidate)) {
            candidate = base + "-" + n++;
        }
        return candidate;
    }
}
