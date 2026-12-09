package com.codequest.controller;

import com.codequest.dto.TutorDtos.*;
import com.codequest.service.AiTutorService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tutor/conversations")
public class TutorController {

    private final AiTutorService aiTutorService;

    public TutorController(AiTutorService aiTutorService) {
        this.aiTutorService = aiTutorService;
    }

    @GetMapping
    public ResponseEntity<List<ConversationSummaryDto>> listConversations(Authentication authentication) {
        return ResponseEntity.ok(aiTutorService.listConversations(authentication.getName()));
    }

    @PostMapping
    public ResponseEntity<ConversationDetailDto> createConversation(
            @Valid @RequestBody CreateConversationRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(aiTutorService.createConversation(authentication.getName(), request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ConversationDetailDto> getConversation(
            @PathVariable Long id,
            Authentication authentication) {
        return ResponseEntity.ok(aiTutorService.getConversation(id, authentication.getName()));
    }

    @PostMapping("/{id}/messages")
    public ResponseEntity<SendMessageResponse> sendMessage(
            @PathVariable Long id,
            @Valid @RequestBody SendMessageRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(aiTutorService.sendMessage(id, authentication.getName(), request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteConversation(
            @PathVariable Long id,
            Authentication authentication) {
        aiTutorService.deleteConversation(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }
}
