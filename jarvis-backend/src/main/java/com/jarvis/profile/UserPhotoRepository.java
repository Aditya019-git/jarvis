package com.jarvis.profile;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserPhotoRepository extends JpaRepository<UserPhoto, String> {
    List<UserPhoto> findByUserIdOrderByCreatedAtDesc(String userId);
    Optional<UserPhoto> findByIdAndUserId(String id, String userId);
    Optional<UserPhoto> findFirstByUserIdAndActiveTrueOrderByCreatedAtDesc(String userId);
}
