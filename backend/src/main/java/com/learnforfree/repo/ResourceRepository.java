package com.learnforfree.repo;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.learnforfree.domain.Resource;

public interface ResourceRepository extends JpaRepository<Resource, UUID> {

    List<Resource> findByLessonIdOrderByCreatedAtAsc(UUID lessonId);

    List<Resource> findByLessonIdIn(Collection<UUID> lessonIds);
}
