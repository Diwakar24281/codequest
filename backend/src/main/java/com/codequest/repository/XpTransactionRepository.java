package com.codequest.repository;

import com.codequest.entity.XpTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface XpTransactionRepository extends JpaRepository<XpTransaction, Long> {
    List<XpTransaction> findTop20ByUserIdOrderByCreatedAtDesc(Long userId);
}
