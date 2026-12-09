package com.codequest.repository;

import com.codequest.entity.TutorMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TutorMessageRepository extends JpaRepository<TutorMessage, Long> {
    List<TutorMessage> findByConversationIdOrderByCreatedAtAscIdAsc(Long conversationId);
}
