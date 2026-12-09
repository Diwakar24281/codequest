package com.codequest.dto;

import com.codequest.entity.MaterialType;
import com.codequest.entity.StudioSourceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class StudioDtos {

    private StudioDtos() {}

    public record CreateTextSourceRequest(
            @NotBlank(message = "Title is required")
            @Size(max = 255, message = "Title must not exceed 255 characters")
            String title,
            @NotBlank(message = "Content is required")
            @Size(max = 100000, message = "Content must not exceed 100000 characters")
            String content
    ) {}

    public record CreateUrlSourceRequest(
            @Size(max = 255, message = "Title must not exceed 255 characters")
            String title,
            @NotBlank(message = "URL is required")
            @Size(max = 500, message = "URL must not exceed 500 characters")
            String url
    ) {}

    public record GenerateMaterialsRequest(
            @NotEmpty(message = "At least one material type is required")
            List<MaterialType> materialTypes
    ) {}

    public record SourceReferenceDto(
            Long id,
            String sectionLabel,
            String citationSpan,
            String excerptText
    ) {}

    public record GeneratedMaterialSummaryDto(
            Long id,
            MaterialType materialType,
            String title,
            Instant createdAt
    ) {}

    public record GeneratedMaterialDetailDto(
            Long id,
            Long sourceId,
            String sourceTitle,
            MaterialType materialType,
            String title,
            String contentJson,
            String mediaUrl,
            Instant createdAt,
            List<SourceReferenceDto> references
    ) {}

    public record StudioSourceSummaryDto(
            Long id,
            StudioSourceType sourceType,
            String title,
            String originalUrlOrPath,
            Instant createdAt
    ) {}

    public record StudioSourceDetailDto(
            Long id,
            StudioSourceType sourceType,
            String title,
            String originalUrlOrPath,
            String extractedTranscriptJson,
            Instant createdAt,
            List<GeneratedMaterialSummaryDto> materials
    ) {}
}
