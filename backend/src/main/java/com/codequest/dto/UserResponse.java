package com.codequest.dto;

import com.codequest.entity.ProgrammingLanguage;
import com.codequest.entity.Role;
import com.codequest.entity.SkillTier;
import com.codequest.entity.User;

public record UserResponse(
        Long id,
        String email,
        String fullName,
        Role role,
        ProgrammingLanguage preferredLanguage,
        SkillTier skillTier,
        int totalXp,
        int currentLevel,
        int currentStreak
) {
    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.getPreferredLanguage(),
                user.getSkillTier(),
                user.getTotalXp(),
                user.getCurrentLevel(),
                user.getCurrentStreak()
        );
    }
}
