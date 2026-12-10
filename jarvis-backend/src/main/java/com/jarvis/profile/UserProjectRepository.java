package com.jarvis.profile;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserProjectRepository extends JpaRepository<UserProject, String> {
    List<UserProject> findByUserIdOrderByUpdatedAtDesc(String userId);
    Optional<UserProject> findByIdAndUserId(String id, String userId);
    List<UserProject> findByUserIdAndIdIn(String userId, List<String> ids);
}
