package com.learnforfree.repo;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.learnforfree.domain.Objective;

public interface ObjectiveRepository extends JpaRepository<Objective, UUID> {

    List<Objective> findBySkillIdOrderByPositionAsc(UUID skillId);

    List<Objective> findBySkillIdIn(Collection<UUID> skillIds);

    @Query("select coalesce(max(o.position), -1) from Objective o where o.skillId = ?1")
    int maxPosition(UUID skillId);
}
