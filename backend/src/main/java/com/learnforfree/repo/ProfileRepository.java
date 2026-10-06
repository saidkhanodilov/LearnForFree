package com.learnforfree.repo;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import com.learnforfree.domain.Profile;

public interface ProfileRepository extends JpaRepository<Profile, UUID> {

    List<Profile> findAllByOrderByCreatedAtDesc();

    @Transactional
    @Modifying
    @Query(value = "insert into lff.profiles (id, email, full_name) values (?1, ?2, ?3) on conflict (id) do nothing",
            nativeQuery = true)
    void insertIfMissing(UUID id, String email, String fullName);
}
