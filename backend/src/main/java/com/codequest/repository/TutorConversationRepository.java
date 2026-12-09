package com.codequest.repository;

import com.codequest.entity.TutorConversation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TutorConversationRepository extends JpaRepository<TutorConversation, Long> {
    List<TutorConversation> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);
    Optional<TutorConversation> findByIdAndUserId(Long id, Long userId);
}
