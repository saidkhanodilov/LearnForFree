package com.learnforfree.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.learnforfree.domain.QuizAttempt;
import com.learnforfree.domain.QuizQuestion;
import com.learnforfree.domain.Skill;
import com.learnforfree.domain.Unit;
import com.learnforfree.repo.LessonRepository;
import com.learnforfree.repo.QuizAttemptRepository;
import com.learnforfree.repo.QuizQuestionRepository;
import com.learnforfree.repo.SkillRepository;
import com.learnforfree.repo.UnitRepository;
import com.learnforfree.security.CurrentUser;

/**
 * Unit quizzes for learners. Correct answers never leave the server before
 * the learner submits, and grading happens here, so the score can't be faked
 * from the browser.
 */
@Service
public class QuizService {

    private final QuizQuestionRepository questions;
    private final QuizAttemptRepository attempts;
    private final UnitRepository units;
    private final SkillRepository skills;
    private final LessonRepository lessons;

    public QuizService(QuizQuestionRepository questions, QuizAttemptRepository attempts, UnitRepository units,
                       SkillRepository skills, LessonRepository lessons) {
        this.questions = questions;
        this.attempts = attempts;
        this.units = units;
        this.skills = skills;
        this.lessons = lessons;
    }

    @Transactional(readOnly = true)
    public Views.QuizView quiz(UUID unitId, CurrentUser user) {
        Unit unit = visibleUnit(unitId, user);
        Skill skill = skills.findById(unit.getSkillId()).orElseThrow();
        List<QuizQuestion> list = questionsOf(unit);
        List<Unit> siblings = units.findBySkillIdOrderByPositionAsc(skill.getId());
        int index = siblings.indexOf(unit);

        UUID nextLesson = null;
        for (Unit next : siblings.subList(index + 1, siblings.size())) {
            var first = lessons.findByUnitIdOrderByPositionAsc(next.getId()).stream().findFirst();
            if (first.isPresent()) {
                nextLesson = first.get().getId();
                break;
            }
        }
        return new Views.QuizView(unit.getId(), unit.getTitle(), index + 1,
                new Views.SkillRef(skill.getSlug(), skill.getTitle(), skill.getAccent()), unit.getPassPercent(),
                list.stream().map(q -> new Views.QuizQuestionView(q.getId(), q.getPrompt(), q.getOptions())).toList(),
                summaries(List.of(unit), user).get(unit.getId()), nextLesson);
    }

    @Transactional
    public Views.QuizResult submit(UUID unitId, Map<UUID, Integer> answers, CurrentUser user) {
        Unit unit = visibleUnit(unitId, user);
        List<QuizQuestion> list = questionsOf(unit);

        int score = 0;
        List<Views.QuestionResult> results = new ArrayList<>();
        for (QuizQuestion q : list) {
            Integer selected = answers.get(q.getId());
            if (selected != null && (selected < 0 || selected >= q.getOptions().size())) selected = null;
            boolean correct = selected != null && selected == q.getCorrectIndex();
            if (correct) score++;
            results.add(new Views.QuestionResult(q.getId(), selected, q.getCorrectIndex(), correct,
                    q.getExplanation()));
        }
        int total = list.size();
        int percent = Math.round(score * 100f / total);
        boolean passed = percent >= unit.getPassPercent();
        attempts.save(new QuizAttempt(user.id(), unit.getId(), score, total, passed));
        return new Views.QuizResult(score, total, percent, unit.getPassPercent(), passed, results);
    }

    /** Quiz status for each unit that has questions; units without a quiz are absent from the map. */
    @Transactional(readOnly = true)
    public Map<UUID, Views.QuizSummary> summaries(Collection<Unit> unitList, CurrentUser user) {
        Map<UUID, Views.QuizSummary> out = new HashMap<>();
        if (unitList.isEmpty()) return out;
        Map<UUID, Long> counts = new HashMap<>();
        for (Object[] row : questions.countPerUnit(unitList.stream().map(Unit::getId).toList())) {
            counts.put((UUID) row[0], (Long) row[1]);
        }
        Map<UUID, List<QuizAttempt>> mine = new HashMap<>();
        if (user.signedIn()) {
            for (QuizAttempt a : attempts.findByUserId(user.id())) {
                mine.computeIfAbsent(a.getUnitId(), k -> new ArrayList<>()).add(a);
            }
        }
        for (Unit u : unitList) {
            Long count = counts.get(u.getId());
            if (count == null) continue;
            List<QuizAttempt> tries = mine.getOrDefault(u.getId(), List.of());
            boolean passed = tries.stream().anyMatch(QuizAttempt::isPassed);
            Integer best = tries.stream().map(QuizAttempt::percent).max(Integer::compare).orElse(null);
            out.put(u.getId(), new Views.QuizSummary(count.intValue(), u.getPassPercent(), passed, best));
        }
        return out;
    }

    /** Every passed attempt, used for streaks (by day) and XP (by unit). */
    @Transactional(readOnly = true)
    public List<QuizAttempt> passedAttempts(UUID userId) {
        return attempts.findByUserId(userId).stream().filter(QuizAttempt::isPassed).toList();
    }

    /** Number of distinct unit quizzes this learner has passed. */
    @Transactional(readOnly = true)
    public int passedCount(UUID userId) {
        return (int) attempts.findByUserId(userId).stream()
                .filter(QuizAttempt::isPassed).map(QuizAttempt::getUnitId).distinct().count();
    }

    private List<QuizQuestion> questionsOf(Unit unit) {
        List<QuizQuestion> list = questions.findByUnitIdOrderByPositionAsc(unit.getId());
        if (list.isEmpty()) throw ApiException.notFound("Quiz");
        return list;
    }

    private Unit visibleUnit(UUID unitId, CurrentUser user) {
        Unit unit = units.findById(unitId).orElseThrow(() -> ApiException.notFound("Quiz"));
        if (!user.admin()) {
            boolean published = skills.findById(unit.getSkillId()).map(Skill::isPublished).orElse(false);
            if (!published) throw ApiException.notFound("Quiz");
        }
        return unit;
    }
}
