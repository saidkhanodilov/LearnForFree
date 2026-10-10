package com.learnforfree.repo;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.learnforfree.domain.Profile;

public interface ProfileRepository extends JpaRepository<Profile, UUID> {

    long countByRole(String role);

    /** Learners who asked for reminders and have at least one device to send them to. */
    @Query("select p from Profile p where p.remindersEnabled = true and exists "
            + "(select s.id from PushSubscription s where s.userId = p.id)")
    List<Profile> findRemindable();

    /** Admin learner list: matches email or name, case-insensitively, newest first. */
    Page<Profile> findByEmailContainingIgnoreCaseOrFullNameContainingIgnoreCase(String email, String fullName,
                                                                               Pageable pageable);

    /**
     * Marks the day's reminder as sent for this learner, but only if it has not
     * been sent yet. Returns 1 for the one instance that wins the claim, 0 for the rest.
     */
    @Transactional
    @Modifying
    @Query("update Profile p set p.lastRemindedOn = :day where p.id = :id "
            + "and (p.lastRemindedOn is null or p.lastRemindedOn < :day)")
    int claimReminder(@Param("id") UUID id, @Param("day") LocalDate day);

    @Transactional
    @Modifying
    @Query(value = "insert into lff.profiles (id, email, full_name) values (?1, ?2, ?3) on conflict (id) do nothing",
            nativeQuery = true)
    void insertIfMissing(UUID id, String email, String fullName);
}
