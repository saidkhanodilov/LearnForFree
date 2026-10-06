package com.learnforfree.repo;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.learnforfree.domain.Unit;

public interface UnitRepository extends JpaRepository<Unit, UUID> {

    List<Unit> findBySkillIdOrderByPositionAsc(UUID skillId);

    List<Unit> findBySkillIdInOrderByPositionAsc(Collection<UUID> skillIds);

    @Query("select coalesce(max(u.position), -1) from Unit u where u.skillId = ?1")
    int maxPosition(UUID skillId);
}
