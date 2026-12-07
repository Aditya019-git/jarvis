package com.jarvis.profile;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PersonalDetailsRepository extends JpaRepository<PersonalDetails, String> {
    Optional<PersonalDetails> findByUserId(String userId);
}
