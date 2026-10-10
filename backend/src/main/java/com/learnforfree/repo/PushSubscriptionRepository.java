package com.learnforfree.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import com.learnforfree.domain.PushSubscription;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, UUID> {

    List<PushSubscription> findByUserId(UUID userId);

    /** Oldest first, so the extra devices beyond a limit are the ones that went unused longest. */
    List<PushSubscription> findByUserIdOrderByCreatedAtAsc(UUID userId);

    Optional<PushSubscription> findByEndpoint(String endpoint);

    long countByUserId(UUID userId);

    /** Devices of everyone whose role is one of the given roles (announcement broadcasts). */
    @org.springframework.data.jpa.repository.Query("select s from PushSubscription s, Profile p where s.userId = p.id and p.role in :roles")
    List<PushSubscription> findForRoles(@org.springframework.data.repository.query.Param("roles") java.util.Collection<String> roles);

    @Transactional
    long deleteByUserIdAndEndpoint(UUID userId, String endpoint);

    /** Forgets a device the push service reports as gone (uninstalled, or permission revoked). */
    @Transactional
    long deleteByEndpoint(String endpoint);
}
