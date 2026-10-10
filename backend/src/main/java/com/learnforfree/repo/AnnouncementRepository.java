package com.learnforfree.repo;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.learnforfree.domain.Announcement;

public interface AnnouncementRepository extends JpaRepository<Announcement, UUID> {

    List<Announcement> findTop50ByAudienceInOrderByCreatedAtDesc(Collection<String> audiences);

    List<Announcement> findTop100ByOrderByCreatedAtDesc();

    long countByAudienceInAndCreatedAtAfter(Collection<String> audiences, Instant after);
}
