package com.codequest.service;

import com.codequest.ai.AiCompletionRequest;
import com.codequest.ai.AiCompletionResponse;
import com.codequest.ai.AiProvider;
import com.codequest.dto.AsyncJobResponse;
import com.codequest.dto.StudioDtos.*;
import com.codequest.entity.*;
import com.codequest.exception.ResourceNotFoundException;
import com.codequest.repository.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class StudioService {

    private static final int MAX_UPLOAD_BYTES = 256 * 1024;
    private static final int MAX_URL_BODY_BYTES = 512 * 1024;
    private static final int MAX_SECTIONS = 20;
    private static final int SECTION_TARGET_CHARS = 1000;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".txt", ".md", ".py", ".java", ".json", ".csv");
    private static final Pattern HTML_TITLE_PATTERN = Pattern.compile("<title[^>]*>(.*?)</title>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private record ExtractedSection(String label, String span, String text) {}

    private final StudioSourceRepository sourceRepository;
    private final GeneratedMaterialRepository materialRepository;
    private final SourceReferenceRepository referenceRepository;
    private final AsyncJobRepository asyncJobRepository;
    private final UserRepository userRepository;
    private final AiProvider aiProvider;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final ExecutorService generationExecutor = Executors.newFixedThreadPool(2);
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public StudioService(
            StudioSourceRepository sourceRepository,
            GeneratedMaterialRepository materialRepository,
            SourceReferenceRepository referenceRepository,
            AsyncJobRepository asyncJobRepository,
            UserRepository userRepository,
            AiProvider aiProvider,
            ObjectMapper objectMapper,
            TransactionTemplate transactionTemplate) {
        this.sourceRepository = sourceRepository;
        this.materialRepository = materialRepository;
        this.referenceRepository = referenceRepository;
        this.asyncJobRepository = asyncJobRepository;
        this.userRepository = userRepository;
        this.aiProvider = aiProvider;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @PreDestroy
    public void shutdown() {
        generationExecutor.shutdownNow();
    }

    @Transactional(readOnly = true)
    public List<StudioSourceSummaryDto> listSources(String email) {
        User user = getUserByEmail(email);
        return sourceRepository.findByUserIdOrderByCreatedAtDescIdDesc(user.getId())
                .stream()
                .map(s -> new StudioSourceSummaryDto(s.getId(), s.getSourceType(), s.getTitle(), s.getOriginalUrlOrPath(), s.getCreatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public StudioSourceDetailDto getSource(Long sourceId, String email) {
        User user = getUserByEmail(email);
        StudioSource source = getSourceOrThrow(sourceId);
        enforceReadAccess(source.getUser(), user);

        List<GeneratedMaterialSummaryDto> materials = materialRepository
                .findBySourceIdOrderByCreatedAtDescIdDesc(source.getId())
                .stream()
                .map(m -> new GeneratedMaterialSummaryDto(m.getId(), m.getMaterialType(), m.getTitle(), m.getCreatedAt()))
                .toList();

        return new StudioSourceDetailDto(
                source.getId(),
                source.getSourceType(),
                source.getTitle(),
                source.getOriginalUrlOrPath(),
                source.getExtractedTranscriptJson(),
                source.getCreatedAt(),
                materials
        );
    }

    @Transactional(readOnly = true)
    public GeneratedMaterialDetailDto getMaterial(Long materialId, String email) {
        User user = getUserByEmail(email);
        GeneratedMaterial material = materialRepository.findById(materialId)
                .orElseThrow(() -> new ResourceNotFoundException("Generated material not found"));
        enforceReadAccess(material.getSource().getUser(), user);

        List<SourceReferenceDto> refs = referenceRepository.findByMaterialIdOrderByIdAsc(material.getId())
                .stream()
                .map(r -> new SourceReferenceDto(r.getId(), r.getSectionLabel(), r.getCitationSpan(), r.getExcerptText()))
                .toList();

        return new GeneratedMaterialDetailDto(
                material.getId(),
                material.getSource().getId(),
                material.getSource().getTitle(),
                material.getMaterialType(),
                material.getTitle(),
                material.getContentJson(),
                material.getMediaUrl(),
                material.getCreatedAt(),
                refs
        );
    }

    @Transactional
    public StudioSourceDetailDto createTextSource(String email, CreateTextSourceRequest request) {
        User user = getUserByEmail(email);
        String cleanText = request.content().trim();
        if (cleanText.isEmpty()) {
            throw new IllegalArgumentException("Content is required");
        }
        return saveExtractedSource(user, StudioSourceType.TEXT, request.title().trim(), null, cleanText);
    }

    @Transactional
    public StudioSourceDetailDto createUploadSource(String email, String title, MultipartFile file) {
        User user = getUserByEmail(email);
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty");
        }
        if (file.getSize() > MAX_UPLOAD_BYTES) {
            throw new IllegalArgumentException("Uploaded file exceeds maximum size of 256 KB");
        }
        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename().trim() : "upload.txt";
        String lower = originalName.toLowerCase(Locale.ROOT);
        boolean allowedExt = ALLOWED_EXTENSIONS.stream().anyMatch(lower::endsWith);
        if (!allowedExt) {
            throw new IllegalArgumentException("Unsupported file type. Allowed: .txt, .md, .py, .java, .json, .csv");
        }

        String text;
        try {
            text = new String(file.getBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException ex) {
            throw new IllegalArgumentException("Failed to read uploaded file");
        }
        if (text.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file contains no readable text");
        }

        String resolvedTitle = (title != null && !title.isBlank()) ? title.trim() : originalName;
        return saveExtractedSource(user, StudioSourceType.UPLOAD, resolvedTitle, originalName, text);
    }

    @Transactional
    public StudioSourceDetailDto createUrlSource(String email, CreateUrlSourceRequest request) {
        User user = getUserByEmail(email);
        URI uri = validatePublicHttpUri(request.url().trim());

        String htmlOrText = fetchPublicUrl(uri);
        String extractedTitle = extractTitleFromHtml(htmlOrText);
        String cleanText = stripHtmlToText(htmlOrText);
        if (cleanText.isBlank()) {
            throw new IllegalArgumentException("No readable text could be extracted from the URL");
        }

        String resolvedTitle = (request.title() != null && !request.title().isBlank())
                ? request.title().trim()
                : (extractedTitle != null && !extractedTitle.isBlank() ? extractedTitle : uri.getHost());

        return saveExtractedSource(user, StudioSourceType.URL, resolvedTitle, uri.toString(), cleanText);
    }

    @Transactional
    public void deleteSource(Long sourceId, String email) {
        User user = getUserByEmail(email);
        StudioSource source = getSourceOrThrow(sourceId);
        if (!source.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("You do not have permission to delete this source");
        }
        sourceRepository.delete(source);
    }

    public AsyncJobResponse enqueueGeneration(Long sourceId, String email, GenerateMaterialsRequest request) {
        List<MaterialType> distinctTypes = request.materialTypes().stream().distinct().toList();

        AsyncJob savedJob = transactionTemplate.execute(status -> {
            User user = getUserByEmail(email);
            StudioSource source = getSourceOrThrow(sourceId);
            if (!source.getUser().getId().equals(user.getId())) {
                throw new AccessDeniedException("You do not have permission to generate from this source");
            }

            AsyncJob job = new AsyncJob();
            job.setUser(user);
            job.setJobType(mapJobType(distinctTypes.get(0)));
            job.setStatus(JobStatus.QUEUED);
            job.setProgressPercent(0);
            try {
                job.setPayloadJson(objectMapper.writeValueAsString(Map.of(
                        "sourceId", source.getId(),
                        "materialTypes", distinctTypes
                )));
            } catch (Exception ex) {
                job.setPayloadJson("{}");
            }
            return asyncJobRepository.save(job);
        });

        if (savedJob == null) {
            throw new IllegalStateException("Failed to enqueue generation job");
        }

        Long jobId = savedJob.getId();
        generationExecutor.submit(() -> processGenerationJob(jobId, sourceId, distinctTypes));
        return AsyncJobResponse.from(savedJob);
    }

    void processGenerationJob(Long jobId, Long sourceId, List<MaterialType> materialTypes) {
        updateJobState(jobId, JobStatus.PROCESSING, 10, null, null, true, false);

        try {
            StudioSource source = sourceRepository.findById(sourceId)
                    .orElseThrow(() -> new ResourceNotFoundException("Studio source not found: " + sourceId));
            List<ExtractedSection> sections = parseSections(source.getExtractedTranscriptJson());

            List<Long> createdIds = new ArrayList<>();
            int total = materialTypes.size();

            for (int i = 0; i < total; i++) {
                MaterialType type = materialTypes.get(i);
                String prompt = buildGenerationPrompt(source.getTitle(), sections, type);
                AiCompletionResponse aiResp = aiProvider.generate(new AiCompletionRequest(
                        "You are CodeQuest AI Learning Studio. Generate accurate, structured educational content strictly grounded in the provided source sections. Return valid JSON.",
                        prompt
                ));

                if (aiResp == null || !aiResp.success() || aiResp.content() == null || aiResp.content().isBlank()) {
                    String err = aiResp != null && aiResp.errorMessage() != null
                            ? aiResp.errorMessage()
                            : "AI provider unavailable during " + type + " generation";
                    updateJobState(jobId, JobStatus.FAILED, (i * 100) / total, null, err, false, true);
                    return;
                }

                String normalizedJson = normalizeContentJson(aiResp.content(), type);
                Long matId = transactionTemplate.execute(status -> {
                    StudioSource managedSource = sourceRepository.findById(sourceId).orElseThrow();
                    GeneratedMaterial material = new GeneratedMaterial();
                    material.setSource(managedSource);
                    material.setMaterialType(type);
                    material.setTitle(managedSource.getTitle() + " — " + formatTypeLabel(type));
                    material.setContentJson(normalizedJson);
                    material = materialRepository.save(material);

                    saveSourceReferences(material, sections, normalizedJson);
                    return material.getId();
                });

                if (matId != null) {
                    createdIds.add(matId);
                }
                int pct = Math.min(95, 10 + (((i + 1) * 85) / total));
                updateJobState(jobId, JobStatus.PROCESSING, pct, null, null, false, false);
            }

            String resultJson = objectMapper.writeValueAsString(Map.of(
                    "sourceId", sourceId,
                    "materialIds", createdIds
            ));
            updateJobState(jobId, JobStatus.COMPLETED, 100, resultJson, null, false, true);
        } catch (Exception ex) {
            updateJobState(jobId, JobStatus.FAILED, 0, null,
                    ex.getMessage() != null ? ex.getMessage() : "Studio generation failed", false, true);
        }
    }

    private void updateJobState(
            Long jobId,
            JobStatus status,
            int progress,
            String resultJson,
            String errorMessage,
            boolean markStarted,
            boolean markCompleted) {
        transactionTemplate.executeWithoutResult(tx -> asyncJobRepository.findById(jobId).ifPresent(job -> {
            job.setStatus(status);
            job.setProgressPercent(progress);
            if (resultJson != null) {
                job.setResultJson(resultJson);
            }
            if (errorMessage != null) {
                job.setErrorMessage(errorMessage);
            }
            if (markStarted && job.getStartedAt() == null) {
                job.setStartedAt(Instant.now());
            }
            if (markCompleted) {
                job.setCompletedAt(Instant.now());
            }
            asyncJobRepository.save(job);
        }));
    }

    private StudioSourceDetailDto saveExtractedSource(
            User user,
            StudioSourceType type,
            String title,
            String origin,
            String cleanText) {
        List<ExtractedSection> sections = chunkIntoSections(cleanText);
        String transcriptJson;
        try {
            transcriptJson = objectMapper.writeValueAsString(Map.of(
                    "sections", sections,
                    "charCount", cleanText.length()
            ));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize extracted sections");
        }

        StudioSource source = new StudioSource();
        source.setUser(user);
        source.setSourceType(type);
        source.setTitle(title.length() > 255 ? title.substring(0, 255) : title);
        source.setOriginalUrlOrPath(origin != null && origin.length() > 500 ? origin.substring(0, 500) : origin);
        source.setExtractedTranscriptJson(transcriptJson);
        source = sourceRepository.save(source);

        return new StudioSourceDetailDto(
                source.getId(),
                source.getSourceType(),
                source.getTitle(),
                source.getOriginalUrlOrPath(),
                source.getExtractedTranscriptJson(),
                source.getCreatedAt(),
                List.of()
        );
    }

    private List<ExtractedSection> chunkIntoSections(String text) {
        List<ExtractedSection> sections = new ArrayList<>();
        int len = text.length();
        int idx = 0;
        int sectionNum = 1;

        while (idx < len && sectionNum <= MAX_SECTIONS) {
            int end = Math.min(len, idx + SECTION_TARGET_CHARS);
            if (end < len) {
                int newline = text.lastIndexOf('\n', end);
                if (newline > idx + 300) {
                    end = newline;
                }
            }
            String chunk = text.substring(idx, end).trim();
            if (!chunk.isEmpty()) {
                sections.add(new ExtractedSection(
                        "Section " + sectionNum,
                        "chars " + (idx + 1) + "-" + end,
                        chunk
                ));
                sectionNum++;
            }
            idx = end;
        }
        return sections;
    }

    private List<ExtractedSection> parseSections(String transcriptJson) {
        if (transcriptJson == null || transcriptJson.isBlank()) {
            return List.of();
        }
        try {
            JsonNode root = objectMapper.readTree(transcriptJson);
            JsonNode arr = root.path("sections");
            if (!arr.isArray()) {
                return List.of();
            }
            List<ExtractedSection> list = new ArrayList<>();
            for (JsonNode n : arr) {
                list.add(new ExtractedSection(
                        n.path("label").asText("Section"),
                        n.path("span").asText("1"),
                        n.path("text").asText("")
                ));
            }
            return list;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String buildGenerationPrompt(String title, List<ExtractedSection> sections, MaterialType type) {
        StringBuilder sb = new StringBuilder();
        sb.append("Source Title: ").append(title).append("\n\n");
        sb.append("Source Sections:\n");
        for (ExtractedSection sec : sections) {
            sb.append("[").append(sec.label()).append(" | ").append(sec.span()).append("]\n")
                    .append(sec.text()).append("\n\n");
        }
        sb.append("Task: Generate ").append(type.name()).append(" strictly from the sections above.\n");
        sb.append(switch (type) {
            case NOTES -> "Return JSON: {\"summary\":\"...\",\"keyPoints\":[\"...\"],\"citedSections\":[\"Section 1\"]}";
            case VISUAL_DIAGRAM -> "Return JSON: {\"diagramType\":\"mermaid\",\"mermaid\":\"flowchart TD\\n  A[Start] --> B[End]\",\"caption\":\"...\",\"citedSections\":[\"Section 1\"]}";
            case QUIZ -> "Return JSON: {\"questions\":[{\"prompt\":\"...\",\"options\":[\"A\",\"B\",\"C\",\"D\"],\"correctIndex\":0,\"explanation\":\"...\"}],\"citedSections\":[\"Section 1\"]}";
            case FLASHCARDS -> "Return JSON: {\"cards\":[{\"front\":\"...\",\"back\":\"...\"}],\"citedSections\":[\"Section 1\"]}";
            case CHALLENGE -> "Return JSON: {\"title\":\"...\",\"description\":\"...\",\"starterCode\":\"...\",\"hints\":[\"...\"],\"citedSections\":[\"Section 1\"]}";
        });
        return sb.toString();
    }

    private String normalizeContentJson(String raw, MaterialType type) {
        String trimmed = raw.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            int lastFence = trimmed.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                trimmed = trimmed.substring(firstNewline + 1, lastFence).trim();
            }
        }
        try {
            objectMapper.readTree(trimmed);
            return trimmed;
        } catch (Exception ignored) {
            try {
                return objectMapper.writeValueAsString(Map.of(
                        "materialType", type.name(),
                        "rawText", trimmed
                ));
            } catch (Exception ex) {
                return "{}";
            }
        }
    }

    private void saveSourceReferences(GeneratedMaterial material, List<ExtractedSection> sections, String contentJson) {
        if (sections.isEmpty()) {
            return;
        }
        List<ExtractedSection> matched = new ArrayList<>();
        for (ExtractedSection sec : sections) {
            if (contentJson.contains(sec.label())) {
                matched.add(sec);
            }
        }
        if (matched.isEmpty()) {
            matched.add(sections.get(0));
            if (sections.size() > 1) {
                matched.add(sections.get(1));
            }
        }
        for (ExtractedSection sec : matched.stream().limit(5).toList()) {
            SourceReference ref = new SourceReference();
            ref.setMaterial(material);
            ref.setSectionLabel(truncate(sec.label(), 120));
            ref.setCitationSpan(truncate(sec.span(), 120));
            ref.setExcerptText(truncate(sec.text(), 600));
            referenceRepository.save(ref);
        }
    }

    URI validatePublicHttpUri(String rawUrl) {
        URI uri;
        try {
            uri = URI.create(rawUrl);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid URL format");
        }
        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "";
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new IllegalArgumentException("Only http and https URLs are supported");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("URL host is missing");
        }
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress addr : addresses) {
                if (addr.isAnyLocalAddress()
                        || addr.isLoopbackAddress()
                        || addr.isLinkLocalAddress()
                        || addr.isSiteLocalAddress()
                        || addr.isMulticastAddress()) {
                    throw new IllegalArgumentException("Private or local network URLs are not permitted");
                }
            }
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Could not resolve URL host");
        }
        return uri;
    }

    private String fetchPublicUrl(URI uri) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(uri)
                    .timeout(Duration.ofSeconds(10))
                    .header("User-Agent", "CodeQuest-Studio-Fetcher/1.0")
                    .GET()
                    .build();
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalArgumentException("Failed to fetch URL (HTTP " + response.statusCode() + ")");
            }
            byte[] body = response.body();
            if (body == null || body.length == 0) {
                throw new IllegalArgumentException("URL returned an empty response");
            }
            int len = Math.min(body.length, MAX_URL_BODY_BYTES);
            return new String(body, 0, len, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Unable to fetch URL content: " + ex.getMessage());
        }
    }

    private String extractTitleFromHtml(String html) {
        Matcher m = HTML_TITLE_PATTERN.matcher(html);
        if (m.find()) {
            return m.group(1).replaceAll("\\s+", " ").trim();
        }
        return null;
    }

    private String stripHtmlToText(String html) {
        return html
                .replaceAll("(?is)<script[^>]*>.*?</script>", " ")
                .replaceAll("(?is)<style[^>]*>.*?</style>", " ")
                .replaceAll("(?s)<[^>]+>", " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replaceAll("[ \\t\\x0B\\f\\r]+", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private JobType mapJobType(MaterialType type) {
        return switch (type) {
            case QUIZ -> JobType.QUIZ_GENERATION;
            case FLASHCARDS -> JobType.FLASHCARD_GENERATION;
            case NOTES, VISUAL_DIAGRAM, CHALLENGE -> JobType.LESSON_GENERATION;
        };
    }

    private String formatTypeLabel(MaterialType type) {
        return switch (type) {
            case NOTES -> "Study Notes";
            case VISUAL_DIAGRAM -> "Visual Diagram";
            case QUIZ -> "Practice Quiz";
            case FLASHCARDS -> "Flashcards";
            case CHALLENGE -> "Coding Challenge";
        };
    }

    private User getUserByEmail(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private StudioSource getSourceOrThrow(Long id) {
        return sourceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Studio source not found"));
    }

    private void enforceReadAccess(User owner, User caller) {
        if (!owner.getId().equals(caller.getId()) && caller.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("You do not have permission to access this studio resource");
        }
    }

    private String truncate(String text, int maxChars) {
        if (text == null || text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, maxChars) + "...";
    }
}
