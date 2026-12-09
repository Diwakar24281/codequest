package com.codequest.dto;

import com.codequest.entity.TutorSender;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class TutorDtos {

    private TutorDtos() {}

    public record CreateConversationRequest(
            @Size(max = 200, message = "Title must not exceed 200 characters")
            String title,
            Long lessonId,
            Long materialId,
            @NotBlank(message = "Message is required")
            @Size(max = 4000, message = "Message must not exceed 4000 characters")
            String message,
            @Size(max = 12000, message = "Code context must not exceed 12000 characters")
            String codeContext
    ) {}

    public record SendMessageRequest(
            @NotBlank(message = "Message is required")
            @Size(max = 4000, message = "Message must not exceed 4000 characters")
            String message,
            @Size(max = 12000, message = "Code context must not exceed 12000 characters")
            String codeContext
    ) {}

    public record TutorMessageDto(
            Long id,
            TutorSender sender,
            String messageText,
            String codeContext,
            Instant createdAt
    ) {}

    public record ConversationSummaryDto(
            Long id,
            Long lessonId,
            Long materialId,
            String title,
            Instant createdAt
    ) {}

    public record ConversationDetailDto(
            Long id,
            Long lessonId,
            String lessonTitle,
            Long materialId,
            String title,
            Instant createdAt,
            List<TutorMessageDto> messages
    ) {}

    public record SendMessageResponse(
            Long conversationId,
            TutorMessageDto userMessage,
            TutorMessageDto assistantMessage,
            String provider,
            String model
    ) {}
}
