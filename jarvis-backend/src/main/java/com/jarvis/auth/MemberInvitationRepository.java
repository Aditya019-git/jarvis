package com.jarvis.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MemberInvitationRepository extends JpaRepository<MemberInvitation, String> {
    Optional<MemberInvitation> findByInviteCode(String inviteCode);
    List<MemberInvitation> findAllByOrderByCreatedAtDesc();
}
