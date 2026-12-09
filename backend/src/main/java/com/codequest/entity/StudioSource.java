package com.codequest.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "studio_sources")
public class StudioSource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 32)
    private StudioSourceType sourceType;

    @Column(name = "original_url_or_path", length = 500)
    private String originalUrlOrPath;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(name = "extracted_transcript_json", columnDefinition = "LONGTEXT")
    private String extractedTranscriptJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public StudioSourceType getSourceType() { return sourceType; }
    public void setSourceType(StudioSourceType sourceType) { this.sourceType = sourceType; }
    public String getOriginalUrlOrPath() { return originalUrlOrPath; }
    public void setOriginalUrlOrPath(String originalUrlOrPath) { this.originalUrlOrPath = originalUrlOrPath; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getExtractedTranscriptJson() { return extractedTranscriptJson; }
    public void setExtractedTranscriptJson(String extractedTranscriptJson) { this.extractedTranscriptJson = extractedTranscriptJson; }
    public Instant getCreatedAt() { return createdAt; }
}
