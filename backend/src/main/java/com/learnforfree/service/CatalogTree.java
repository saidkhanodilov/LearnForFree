package com.learnforfree.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.learnforfree.domain.Lesson;
import com.learnforfree.domain.Skill;
import com.learnforfree.domain.Unit;
import com.learnforfree.repo.LessonRepository;
import com.learnforfree.repo.SkillRepository;
import com.learnforfree.repo.UnitRepository;

/**
 * The whole course catalogue in memory, loaded with three queries. A learning
 * site has hundreds of lessons, not millions, so this keeps every page to a
 * constant number of round-trips instead of one query per unit.
 */
final class CatalogTree {

    final List<Skill> skills;
    final Map<UUID, Skill> skillById = new HashMap<>();
    final Map<UUID, List<Unit>> unitsBySkill = new HashMap<>();
    final Map<UUID, Unit> unitById = new HashMap<>();
    final Map<UUID, List<Lesson>> lessonsByUnit = new HashMap<>();
    final Map<UUID, Lesson> lessonById = new HashMap<>();

    private CatalogTree(List<Skill> skills, List<Unit> units, List<Lesson> lessons) {
        this.skills = skills;
        skills.forEach(s -> skillById.put(s.getId(), s));
        for (Unit u : units) {
            unitsBySkill.computeIfAbsent(u.getSkillId(), k -> new ArrayList<>()).add(u);
            unitById.put(u.getId(), u);
        }
        for (Lesson l : lessons) {
            lessonsByUnit.computeIfAbsent(l.getUnitId(), k -> new ArrayList<>()).add(l);
            lessonById.put(l.getId(), l);
        }
    }

    static CatalogTree load(SkillRepository skills, UnitRepository units, LessonRepository lessons,
                            boolean includeUnpublished) {
        List<Skill> s = includeUnpublished
                ? skills.findAllByOrderByPositionAscCreatedAtAsc()
                : skills.findAllByPublishedTrueOrderByPositionAscCreatedAtAsc();
        List<Unit> u = s.isEmpty() ? List.of()
                : units.findBySkillIdInOrderByPositionAsc(s.stream().map(Skill::getId).toList());
        List<Lesson> l = u.isEmpty() ? List.of()
                : lessons.findByUnitIdInOrderByPositionAsc(u.stream().map(Unit::getId).toList());
        return new CatalogTree(s, u, l);
    }

    /** The same tree without unpublished skills, built from memory rather than the database. */
    CatalogTree publishedOnly() {
        List<Skill> visibleSkills = skills.stream().filter(Skill::isPublished).toList();
        List<Unit> visibleUnits = visibleSkills.stream().flatMap(s -> units(s.getId()).stream()).toList();
        List<Lesson> visibleLessons = visibleUnits.stream().flatMap(u -> lessons(u.getId()).stream()).toList();
        return new CatalogTree(visibleSkills, visibleUnits, visibleLessons);
    }

    List<Unit> units(UUID skillId) {
        return unitsBySkill.getOrDefault(skillId, List.of());
    }

    List<Lesson> lessons(UUID unitId) {
        return lessonsByUnit.getOrDefault(unitId, List.of());
    }

    /** All lessons of a skill in learning order. */
    List<Lesson> lessonsOfSkill(UUID skillId) {
        List<Lesson> out = new ArrayList<>();
        for (Unit u : units(skillId)) out.addAll(lessons(u.getId()));
        return out;
    }

    Skill skillOfLesson(Lesson lesson) {
        Unit unit = unitById.get(lesson.getUnitId());
        return unit == null ? null : skillById.get(unit.getSkillId());
    }

    Views.SkillCard card(Skill s, Set<UUID> completed) {
        List<Lesson> all = lessonsOfSkill(s.getId());
        int seconds = all.stream().mapToInt(l -> l.getDurationSeconds() == null ? 0 : l.getDurationSeconds()).sum();
        int done = (int) all.stream().filter(l -> completed.contains(l.getId())).count();
        return new Views.SkillCard(s.getId(), s.getSlug(), s.getTitle(), s.getSummary(), s.getLevel(),
                s.getAccent(), s.isPublished(), units(s.getId()).size(), all.size(), Math.round(seconds / 60f), done);
    }

    static Views.LessonItem item(Lesson l, Set<UUID> completed) {
        return new Views.LessonItem(l.getId(), l.getTitle(), l.getKind().name(), l.getDurationSeconds(),
                completed.contains(l.getId()));
    }
}
