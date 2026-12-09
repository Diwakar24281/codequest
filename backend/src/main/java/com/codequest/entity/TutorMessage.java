package com.codequest.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "tutor_messages")
public class TutorMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private TutorConversation conversation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TutorSender sender;

    @Column(name = "message_text", nullable = false, columnDefinition = "LONGTEXT")
    private String messageText;

    @Column(name = "code_context", columnDefinition = "TEXT")
    private String codeContext;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public TutorConversation getConversation() { return conversation; }
    public void setConversation(TutorConversation conversation) { this.conversation = conversation; }
    public TutorSender getSender() { return sender; }
    public void setSender(TutorSender sender) { this.sender = sender; }
    public String getMessageText() { return messageText; }
    public void setMessageText(String messageText) { this.messageText = messageText; }
    public String getCodeContext() { return codeContext; }
    public void setCodeContext(String codeContext) { this.codeContext = codeContext; }
    public Instant getCreatedAt() { return createdAt; }
}
