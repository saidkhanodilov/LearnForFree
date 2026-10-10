package com.learnforfree.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.learnforfree.domain.Lesson;
import com.learnforfree.domain.LessonObjective;
import com.learnforfree.domain.Profile;
import com.learnforfree.domain.QuizQuestion;
import com.learnforfree.domain.Resource;
import com.learnforfree.domain.Skill;
import com.learnforfree.domain.Unit;
import com.learnforfree.repo.LearningPathRepository;
import com.learnforfree.repo.LessonObjectiveRepository;
import com.learnforfree.repo.LessonProgressRepository;
import com.learnforfree.repo.ObjectiveRepository;
import com.learnforfree.repo.LessonRepository;
import com.learnforfree.repo.ProfileRepository;
import com.learnforfree.repo.QuizAttemptRepository;
import com.learnforfree.repo.QuizQuestionRepository;
import com.learnforfree.repo.ResourceRepository;
import com.learnforfree.repo.SkillRepository;
import com.learnforfree.repo.UnitRepository;
import com.learnforfree.service.AdminViews.AdminLesson;
import com.learnforfree.service.AdminViews.AdminSkill;
import com.learnforfree.service.AdminViews.AdminUnit;
import com.learnforfree.service.AdminViews.AdminUser;
import com.learnforfree.service.AdminViews.LessonRequest;
import com.learnforfree.service.AdminViews.SkillRequest;
import com.learnforfree.service.AdminViews.UnitRequest;

/** Everything behind /api/admin. Callers are already verified admins. */
@Service
@Transactional
public class AdminService {

    private static final Logger log = LoggerFactory.getLogger(AdminService.class);

    private final SkillRepository skills;
    private final UnitRepository units;
    private final LessonRepository lessons;
    private final ResourceRepository resources;
    private final ProfileRepository profiles;
    private final LessonProgressRepository progress;
    private final StorageClient storage;
    private final NativeInspector inspector;
    private final QuizQuestionRepository questions;
    private final QuizAttemptRepository attempts;
    private final ObjectiveRepository objectives;
    private final LessonObjectiveRepository tags;
    private final LearningPathRepository paths;

    public AdminService(SkillRepository skills, UnitRepository units, LessonRepository lessons,
                        ResourceRepository resources, ProfileRepository profiles,
                        LessonProgressRepository progress, StorageClient storage, NativeInspector inspector,
                        QuizQuestionRepository questions, QuizAttemptRepository attempts,
                        ObjectiveRepository objectives, LessonObjectiveRepository tags,
                        LearningPathRepository paths) {
        this.objectives = objectives;
        this.tags = tags;
        this.paths = paths;
        this.skills = skills;
        this.units = units;
        this.lessons = lessons;
        this.resources = resources;
        this.profiles = profiles;
        this.progress = progress;
        this.storage = storage;
        this.inspector = inspector;
        this.questions = questions;
        this.attempts = attempts;
    }

    // ---- overview & users --------------------------------------------------

    /** Dashboard numbers, all counted in the database so the page stays fast as the site grows. */
    @Transactional(readOnly = true)
    public AdminViews.Overview overview() {
        long admins = profiles.countByRole(Profile.ROLE_ADMIN);
        long learners = profiles.count() - admins;
        Instant weekAgo = Instant.now().minus(Duration.ofDays(7));
        return new AdminViews.Overview(learners, admins, skills.count(), skills.countByPublishedTrue(),
                lessons.count(), progress.count(), progress.countActiveUsersSince(weekAgo),
                attempts.count(), attempts.countByPassedTrue(), completionsPerDay(14),
                inspector.available(), profiles.countByRole(Profile.ROLE_TEACHER), paths.count());
    }

    /** One entry per UTC day for the last {@code days} days, oldest first, with zeros for quiet days. */
    private List<AdminViews.DayCount> completionsPerDay(int days) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Map<LocalDate, Long> counts = new HashMap<>();
        for (Object[] row : progress.countCompletionsPerDaySince(today.minusDays(days - 1L).atStartOfDay(ZoneOffset.UTC).toInstant())) {
            Object day = row[0];
            LocalDate date = day instanceof java.sql.Date sqlDate ? sqlDate.toLocalDate() : (LocalDate) day;
            counts.put(date, ((Number) row[1]).longValue());
        }
        List<AdminViews.DayCount> series = new ArrayList<>();
        for (int i = days - 1; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            series.add(new AdminViews.DayCount(day, counts.getOrDefault(day, 0L)));
        }
        return series;
    }

    /** One page of learners, newest first. The query matches email or name, case-insensitively. */
    @Transactional(readOnly = true)
    public AdminViews.UserPage users(String query, int page, int size) {
        String q = query == null ? "" : query.strip();
        PageRequest request = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Profile> result = q.isEmpty()
                ? profiles.findAll(request)
                : profiles.findByEmailContainingIgnoreCaseOrFullNameContainingIgnoreCase(q, q, request);

        List<UUID> ids = result.getContent().stream().map(Profile::getId).toList();
        Map<UUID, Long> counts = new HashMap<>();
        if (!ids.isEmpty()) {
            for (Object[] row : progress.countForUsers(ids)) counts.put((UUID) row[0], (Long) row[1]);
        }
        List<AdminUser> items = result.getContent().stream()
                .map(p -> new AdminUser(p.getId(), p.getEmail(), p.getFullName(), p.getRole(), p.getCreatedAt(),
                        p.getLastSeenAt(), counts.getOrDefault(p.getId(), 0L)))
                .toList();
        return new AdminViews.UserPage(items, result.getTotalElements(), page, size);
    }

    public void setRole(UUID userId, String role, UUID actingAdmin) {
        if (userId.equals(actingAdmin) && !Profile.ROLE_ADMIN.equals(role)) {
            throw ApiException.badRequest("You cannot remove your own admin role");
        }
        Profile p = profiles.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        p.setRole(role);
        log.info("Admin {} set role of {} to {}", actingAdmin, userId, role);
    }

    // ---- skills ------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<Views.SkillCard> listSkills() {
        return listSkills(null);
    }

    /** All courses, or only those owned by {@code owner} when it is not null. */
    @Transactional(readOnly = true)
    public List<Views.SkillCard> listSkills(UUID owner) {
        CatalogTree tree = CatalogTree.load(skills, units, lessons, true);
        return tree.skills.stream()
                .filter(s -> owner == null || owner.equals(s.getOwnerId()))
                .map(s -> tree.card(s, Collections.emptySet())).toList();
    }

    @Transactional(readOnly = true)
    public AdminSkill skill(UUID id) {
        Skill s = findSkill(id);
        List<Unit> unitList = units.findBySkillIdOrderByPositionAsc(id);
        List<Lesson> lessonList = unitList.isEmpty() ? List.of()
                : lessons.findByUnitIdInOrderByPositionAsc(unitList.stream().map(Unit::getId).toList());
        Map<UUID, List<Views.ResourceView>> files = new HashMap<>();
        if (!lessonList.isEmpty()) {
            for (Resource r : resources.findByLessonIdIn(lessonList.stream().map(Lesson::getId).toList())) {
                files.computeIfAbsent(r.getLessonId(), k -> new ArrayList<>()).add(CatalogService.resourceView(r));
            }
        }
        Map<UUID, List<AdminViews.AdminQuestion>> quiz = new HashMap<>();
        if (!unitList.isEmpty()) {
            for (QuizQuestion q : questions.findByUnitIdInOrderByPositionAsc(unitList.stream().map(Unit::getId).toList())) {
                quiz.computeIfAbsent(q.getUnitId(), k -> new ArrayList<>()).add(new AdminViews.AdminQuestion(
                        q.getId(), q.getPrompt(), q.getOptions(), q.getCorrectIndex(), q.getExplanation()));
            }
        }
        Map<UUID, Set<UUID>> tagsByLesson = new HashMap<>();
        if (!lessonList.isEmpty()) {
            for (LessonObjective t : tags.findByLessonIdIn(lessonList.stream().map(Lesson::getId).toList())) {
                tagsByLesson.computeIfAbsent(t.getLessonId(), k -> new HashSet<>()).add(t.getObjectiveId());
            }
        }
        List<ManageViews.ObjectiveAdmin> objectiveList = objectives.findBySkillIdOrderByPositionAsc(id).stream()
                .map(o -> new ManageViews.ObjectiveAdmin(o.getId(), o.getText(), o.getPosition())).toList();
        List<AdminUnit> unitViews = unitList.stream().map(u -> new AdminUnit(u.getId(), u.getTitle(), u.getSummary(),
                lessonList.stream().filter(l -> l.getUnitId().equals(u.getId()))
                        .map(l -> adminLesson(l, files.getOrDefault(l.getId(), List.of()),
                                tagsByLesson.getOrDefault(l.getId(), Set.of()))).toList(),
                u.getPassPercent(), quiz.getOrDefault(u.getId(), List.of())))
                .toList();
        return new AdminSkill(s.getId(), s.getSlug(), s.getTitle(), s.getSummary(), s.getDescription(), s.getLevel(),
                s.getAccent(), s.isPublished(), s.getUpdatedAt(), unitViews, objectiveList);
    }

    public AdminSkill createSkill(SkillRequest req) {
        return createSkill(req, null);
    }

    /** Creates a course owned by {@code ownerId} (the teacher who made it, or an admin). */
    public AdminSkill createSkill(SkillRequest req, UUID ownerId) {
        Skill s = new Skill();
        apply(s, req);
        s.setPosition(skills.maxPosition() + 1);
        s.setOwnerId(ownerId);
        skills.save(s);
        log.info("Skill created: {}", s.getSlug());
        return skill(s.getId());
    }

    public AdminSkill updateSkill(UUID id, SkillRequest req) {
        Skill s = findSkill(id);
        apply(s, req);
        return skill(id);
    }

    public void deleteSkill(UUID id) {
        Skill s = findSkill(id);
        List<String> files = new ArrayList<>();
        for (Unit u : units.findBySkillIdOrderByPositionAsc(id)) files.addAll(storagePathsOfUnit(u.getId()));
        skills.delete(s);
        skills.flush();
        storage.delete(files);
        log.info("Skill deleted: {}", s.getSlug());
    }

    public void moveSkill(UUID id, String direction) {
        swap(skills.findAllByOrderByPositionAscCreatedAtAsc(), findSkill(id), direction,
                Skill::getPosition, Skill::setPosition);
    }

    private void apply(Skill s, SkillRequest req) {
        String slug = req.slug() == null || req.slug().isBlank() ? ContentFormat.slugify(req.title()) : req.slug();
        if (!slug.equals(s.getSlug())) {
            String base = slug;
            for (int i = 2; skills.existsBySlug(slug); i++) slug = base + "-" + i;
            s.setSlug(slug);
        }
        s.setTitle(req.title().strip());
        s.setSummary(Objects.requireNonNullElse(req.summary(), "").strip());
        s.setDescription(Objects.requireNonNullElse(req.description(), ""));
        s.setLevel(req.level() == null ? "Beginner" : req.level());
        s.setAccent(req.accent() == null ? "#1F6F50" : req.accent().toUpperCase());
        s.setPublished(req.published());
    }

    // ---- units -------------------------------------------------------------

    public AdminSkill createUnit(UUID skillId, UnitRequest req) {
        findSkill(skillId);
        Unit u = new Unit(skillId);
        u.setTitle(req.title().strip());
        u.setSummary(Objects.requireNonNullElse(req.summary(), "").strip());
        u.setPosition(units.maxPosition(skillId) + 1);
        units.save(u);
        return skill(skillId);
    }

    public AdminSkill updateUnit(UUID id, UnitRequest req) {
        Unit u = findUnit(id);
        u.setTitle(req.title().strip());
        u.setSummary(Objects.requireNonNullElse(req.summary(), "").strip());
        return skill(u.getSkillId());
    }

    public AdminSkill deleteUnit(UUID id) {
        Unit u = findUnit(id);
        List<String> files = storagePathsOfUnit(id);
        units.delete(u);
        units.flush();
        storage.delete(files);
        return skill(u.getSkillId());
    }

    public AdminSkill moveUnit(UUID id, String direction) {
        Unit u = findUnit(id);
        swap(units.findBySkillIdOrderByPositionAsc(u.getSkillId()), u, direction, Unit::getPosition, Unit::setPosition);
        return skill(u.getSkillId());
    }

    // ---- lessons -----------------------------------------------------------

    public AdminSkill createLesson(UUID unitId, LessonRequest req) {
        Unit u = findUnit(unitId);
        Lesson l = new Lesson(unitId);
        apply(l, req);
        l.setPosition(lessons.maxPosition(unitId) + 1);
        lessons.save(l);
        return skill(u.getSkillId());
    }

    public AdminSkill updateLesson(UUID id, LessonRequest req) {
        Lesson l = findLesson(id);
        apply(l, req);
        return skill(findUnit(l.getUnitId()).getSkillId());
    }

    public AdminSkill deleteLesson(UUID id) {
        Lesson l = findLesson(id);
        List<String> files = storagePathsOfLesson(l);
        lessons.delete(l);
        lessons.flush();
        storage.delete(files);
        return skill(findUnit(l.getUnitId()).getSkillId());
    }

    public AdminSkill moveLesson(UUID id, String direction) {
        Lesson l = findLesson(id);
        swap(lessons.findByUnitIdOrderByPositionAsc(l.getUnitId()), l, direction,
                Lesson::getPosition, Lesson::setPosition);
        return skill(findUnit(l.getUnitId()).getSkillId());
    }

    private void apply(Lesson l, LessonRequest req) {
        l.setTitle(req.title().strip());
        l.setKind(req.kind());
        l.setBody(Objects.requireNonNullElse(req.body(), ""));
        String embed = ContentFormat.toEmbedUrl(req.videoLink());
        l.setVideoUrl(embed);
        // A manual duration is only used when no uploaded file reports its own.
        if (l.getVideoStoragePath() == null || l.getDurationSeconds() == null) {
            Integer minutes = req.durationMinutes();
            l.setDurationSeconds(minutes == null || minutes <= 0 ? null : Math.min(minutes, 1440) * 60);
        }
    }

    // ---- unit quizzes -------------------------------------------------------

    public AdminSkill updateQuizSettings(UUID unitId, AdminViews.QuizSettingsRequest req) {
        Unit u = findUnit(unitId);
        u.setPassPercent(req.passPercent());
        return skill(u.getSkillId());
    }

    public AdminSkill createQuestion(UUID unitId, AdminViews.QuestionRequest req) {
        Unit u = findUnit(unitId);
        QuizQuestion q = new QuizQuestion(unitId);
        apply(q, req);
        q.setPosition(questions.maxPosition(unitId) + 1);
        questions.save(q);
        return skill(u.getSkillId());
    }

    public AdminSkill updateQuestion(UUID id, AdminViews.QuestionRequest req) {
        QuizQuestion q = findQuestion(id);
        apply(q, req);
        return skill(findUnit(q.getUnitId()).getSkillId());
    }

    public AdminSkill deleteQuestion(UUID id) {
        QuizQuestion q = findQuestion(id);
        questions.delete(q);
        return skill(findUnit(q.getUnitId()).getSkillId());
    }

    public AdminSkill moveQuestion(UUID id, String direction) {
        QuizQuestion q = findQuestion(id);
        swap(questions.findByUnitIdOrderByPositionAsc(q.getUnitId()), q, direction,
                QuizQuestion::getPosition, QuizQuestion::setPosition);
        return skill(findUnit(q.getUnitId()).getSkillId());
    }

    private static void apply(QuizQuestion q, AdminViews.QuestionRequest req) {
        List<String> options = req.options().stream().map(String::strip).toList();
        if (req.correctIndex() >= options.size()) throw ApiException.badRequest("Pick which answer is correct");
        if (options.stream().distinct().count() != options.size()) {
            throw ApiException.badRequest("Each answer must be different");
        }
        q.setPrompt(req.prompt().strip());
        q.setOptions(options);
        q.setCorrectIndex(req.correctIndex());
        q.setExplanation(Objects.requireNonNullElse(req.explanation(), "").strip());
    }

    private QuizQuestion findQuestion(UUID id) {
        return questions.findById(id).orElseThrow(() -> ApiException.notFound("Question"));
    }

    // ---- uploads -----------------------------------------------------------

    /** Stores a lesson video. The previous file, if any, is replaced. */
    public AdminSkill uploadVideo(UUID lessonId, MultipartFile file) {
        Lesson l = findLesson(lessonId);
        Stored stored = store(lessonId, file, true);
        String old = l.getVideoStoragePath();
        l.setVideoStoragePath(stored.path());
        l.setVideoMime(stored.mime());
        l.setVideoUrl(null);
        if (stored.inspection().durationSeconds() != null) {
            l.setDurationSeconds((int) Math.round(stored.inspection().durationSeconds()));
        }
        if (old != null) storage.delete(List.of(old));
        return skill(findUnit(l.getUnitId()).getSkillId());
    }

    public AdminSkill removeVideo(UUID lessonId) {
        Lesson l = findLesson(lessonId);
        if (l.getVideoStoragePath() != null) storage.delete(List.of(l.getVideoStoragePath()));
        l.setVideoStoragePath(null);
        l.setVideoMime(null);
        return skill(findUnit(l.getUnitId()).getSkillId());
    }

    public AdminSkill uploadResource(UUID lessonId, String title, MultipartFile file) {
        Lesson l = findLesson(lessonId);
        Stored stored = store(lessonId, file, false);
        String cleanTitle = title == null || title.isBlank() ? stored.fileName() : title.strip();
        if (cleanTitle.length() > 160) cleanTitle = cleanTitle.substring(0, 160);
        resources.save(new Resource(lessonId, cleanTitle, stored.fileName(), stored.path(), stored.mime(),
                stored.inspection().sizeBytes()));
        return skill(findUnit(l.getUnitId()).getSkillId());
    }

    public AdminSkill deleteResource(UUID resourceId) {
        Resource r = resources.findById(resourceId).orElseThrow(() -> ApiException.notFound("File"));
        Lesson l = findLesson(r.getLessonId());
        resources.delete(r);
        resources.flush();
        storage.delete(List.of(r.getStoragePath()));
        return skill(findUnit(l.getUnitId()).getSkillId());
    }

    private record Stored(String path, String mime, String fileName, NativeInspector.Result inspection) {
    }

    /**
     * Saves the upload to a temp file, lets the C++ inspector identify it,
     * applies {@link FilePolicy}, then streams it to Supabase Storage.
     */
    private Stored store(UUID lessonId, MultipartFile file, boolean video) {
        if (file == null || file.isEmpty()) throw ApiException.badRequest("Choose a file to upload");
        String fileName = FilePolicy.safeFileName(file.getOriginalFilename());
        Path temp = null;
        try {
            temp = Files.createTempFile("lff-upload-", ".bin");
            file.transferTo(temp);
            NativeInspector.Result r = inspector.inspect(temp);
            if (video) FilePolicy.checkVideo(r, fileName);
            else FilePolicy.checkResource(r, fileName);

            String mime = FilePolicy.storedMime(r);
            String path = "lessons/" + lessonId + "/" + UUID.randomUUID() + "/" + fileName;
            storage.upload(path, temp, mime);
            log.info("Stored {} ({} bytes, {}) for lesson {}", fileName, r.sizeBytes(), r.type(), lessonId);
            return new Stored(path, mime, fileName, r);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not read the upload");
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // temp dir is cleaned by the OS eventually
                }
            }
        }
    }

    // ---- helpers -----------------------------------------------------------

    private AdminLesson adminLesson(Lesson l, List<Views.ResourceView> files, Set<UUID> objectiveIds) {
        return new AdminLesson(l.getId(), l.getTitle(), l.getKind().name(), l.getBody(), l.getVideoUrl(),
                l.getVideoStoragePath() != null, l.getVideoMime(), l.getDurationSeconds(), files,
                List.copyOf(objectiveIds));
    }

    private List<String> storagePathsOfUnit(UUID unitId) {
        List<String> out = new ArrayList<>();
        for (Lesson l : lessons.findByUnitIdOrderByPositionAsc(unitId)) out.addAll(storagePathsOfLesson(l));
        return out;
    }

    private List<String> storagePathsOfLesson(Lesson l) {
        List<String> out = new ArrayList<>();
        if (l.getVideoStoragePath() != null) out.add(l.getVideoStoragePath());
        resources.findByLessonIdOrderByCreatedAtAsc(l.getId()).forEach(r -> out.add(r.getStoragePath()));
        return out;
    }

    private Skill findSkill(UUID id) {
        return skills.findById(id).orElseThrow(() -> ApiException.notFound("Skill"));
    }

    private Unit findUnit(UUID id) {
        return units.findById(id).orElseThrow(() -> ApiException.notFound("Unit"));
    }

    private Lesson findLesson(UUID id) {
        return lessons.findById(id).orElseThrow(() -> ApiException.notFound("Lesson"));
    }

    /** Swaps an item with its neighbour; positions are renumbered 0..n-1 on the way. */
    private static <T> void swap(List<T> ordered, T item, String direction,
                                 java.util.function.ToIntFunction<T> getPos,
                                 java.util.function.ObjIntConsumer<T> setPos) {
        List<T> list = new ArrayList<>(ordered);
        int i = list.indexOf(item);
        int j = "up".equals(direction) ? i - 1 : i + 1;
        if (i < 0 || j < 0 || j >= list.size()) return;
        Collections.swap(list, i, j);
        for (int k = 0; k < list.size(); k++) {
            if (getPos.applyAsInt(list.get(k)) != k) setPos.accept(list.get(k), k);
        }
    }
}
