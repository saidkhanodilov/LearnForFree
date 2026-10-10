package com.learnforfree.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.learnforfree.domain.Skill;

public interface SkillRepository extends JpaRepository<Skill, UUID> {

    Optional<Skill> findBySlug(String slug);

    boolean existsBySlug(String slug);

    long countByPublishedTrue();

    List<Skill> findByOwnerIdOrderByPositionAscCreatedAtAsc(UUID ownerId);

    List<Skill> findAllByOrderByPositionAscCreatedAtAsc();

    List<Skill> findAllByPublishedTrueOrderByPositionAscCreatedAtAsc();

    @Query("select coalesce(max(s.position), -1) from Skill s")
    int maxPosition();
}
