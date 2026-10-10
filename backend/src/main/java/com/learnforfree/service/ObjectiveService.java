package com.learnforfree.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.learnforfree.domain.Lesson;
import com.learnforfree.domain.LessonObjective;
import com.learnforfree.domain.Objective;
import com.learnforfree.domain.Skill;
import com.learnforfree.repo.LessonObjectiveRepository;
import com.learnforfree.repo.ObjectiveRepository;
import com.learnforfree.security.CurrentUser;

/**
 * Learning objectives: what a learner should know by the end of a course. Teachers write them and tag lessons
 * with the objectives each lesson teaches. Learners see a checklist that ticks off as they finish those lessons.
 */
@Service
public class ObjectiveService {

    private static final int MAX_PER_LESSON = 50;

    private final ContentManager content;
    private final ObjectiveRepository objectives;
    private final LessonObjectiveRepository tags;

    public ObjectiveService(ContentManager content, ObjectiveRepository objectives, LessonObjectiveRepository tags) {
        this.content = content;
        this.objectives = objectives;
        this.tags = tags;
    }

    @Transactional(readOnly = true)
    public List<ManageViews.ObjectiveAdmin> list(UUID skillId, CurrentUser user) {
        content.requireSkill(skillId, user);
        return view(skillId);
    }

    @Transactional
    public List<ManageViews.ObjectiveAdmin> create(UUID skillId, String text, CurrentUser user) {
        content.requireSkill(skillId, user);
        objectives.save(new Objective(skillId, text.strip(), objectives.maxPosition(skillId) + 1));
        return view(skillId);
    }

    @Transactional
    public List<ManageViews.ObjectiveAdmin> update(UUID id, String text, CurrentUser user) {
        Objective o = find(id);
        content.requireSkill(o.getSkillId(), user);
        o.setText(text.strip());
        return view(o.getSkillId());
    }

    @Transactional
    public List<ManageViews.ObjectiveAdmin> delete(UUID id, CurrentUser user) {
        Objective o = find(id);
        content.requireSkill(o.getSkillId(), user);
        tags.deleteByObjectiveId(id);
        objectives.delete(o);
        return view(o.getSkillId());
    }

    /** Swaps the objective with its neighbour, the same way courses, units and lessons are reordered. */
    @Transactional
    public List<ManageViews.ObjectiveAdmin> move(UUID id, String direction, CurrentUser user) {
        Objective o = find(id);
        content.requireSkill(o.getSkillId(), user);
        List<Objective> siblings = new ArrayList<>(objectives.findBySkillIdOrderByPositionAsc(o.getSkillId()));
        int index = siblings.indexOf(o);
        int target = "up".equals(direction) ? index - 1 : index + 1;
        if (index >= 0 && target >= 0 && target < siblings.size()) {
            Objective other = siblings.get(target);
            int tmp = o.getPosition();
            o.setPosition(other.getPosition());
            other.setPosition(tmp);
        }
        return view(o.getSkillId());
    }

    /**
     * Replaces the objectives a lesson teaches. Every objective must belong to the lesson's own course, so a
     * teacher cannot tag a lesson with another course's objectives.
     */
    @Transactional
    public void tagLesson(UUID lessonId, List<UUID> objectiveIds, CurrentUser user) {
        Skill skill = content.skillOfLesson(lessonId, user);
        if (objectiveIds.size() > MAX_PER_LESSON) throw ApiException.badRequest("Too many objectives for one lesson");
        List<UUID> distinct = objectiveIds.stream().distinct().toList();
        for (UUID oid : distinct) {
            Objective o = find(oid);
            if (!o.getSkillId().equals(skill.getId())) {
                throw ApiException.badRequest("An objective belongs to a different course");
            }
        }
        tags.deleteByLessonId(lessonId);
        tags.flush(); // delete before insert, so a re-tagged pair does not clash on the primary key
        tags.saveAll(distinct.stream().map(oid -> new LessonObjective(lessonId, oid)).toList());
    }

    private Objective find(UUID id) {
        return objectives.findById(id).orElseThrow(() -> ApiException.notFound("Objective"));
    }

    private List<ManageViews.ObjectiveAdmin> view(UUID skillId) {
        return objectives.findBySkillIdOrderByPositionAsc(skillId).stream()
                .map(o -> new ManageViews.ObjectiveAdmin(o.getId(), o.getText(), o.getPosition())).toList();
    }
}
