package com.codequest.repository;

import com.codequest.entity.Role;
import com.codequest.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<User> findTop20ByRoleOrderByTotalXpDescIdAsc(Role role);
}
