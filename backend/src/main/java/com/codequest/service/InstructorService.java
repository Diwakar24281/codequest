package com.codequest.service;

import com.codequest.ai.AiCompletionRequest;
import com.codequest.ai.AiCompletionResponse;
import com.codequest.ai.AiProvider;
import com.codequest.dto.InstructorDtos.InstructorTimelineResponse;
import com.codequest.dto.InstructorDtos.TimelineStepDto;
import com.codequest.entity.Lesson;
import com.codequest.exception.AiUnavailableException;
import com.codequest.exception.ResourceNotFoundException;
import com.codequest.repository.LessonRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class InstructorService {

    private static final Pattern CODE_BLOCK_PATTERN = Pattern.compile("```(?:\\w+)?\\s*([\\s\\S]*?)```");

    private final LessonRepository lessonRepository;
    private final AiProvider aiProvider;
    private final ObjectMapper objectMapper;

    public InstructorService(
            LessonRepository lessonRepository,
            AiProvider aiProvider,
            ObjectMapper objectMapper) {
        this.lessonRepository = lessonRepository;
        this.aiProvider = aiProvider;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public InstructorTimelineResponse getTimeline(Long lessonId) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found"));

        if (lesson.getInstructorTimelineJson() != null && !lesson.getInstructorTimelineJson().isBlank()) {
            List<TimelineStepDto> parsed = parseStepsJson(lesson.getInstructorTimelineJson());
            if (!parsed.isEmpty()) {
                return new InstructorTimelineResponse(
                        lesson.getId(),
                        lesson.getTitle(),
                        lesson.getAudioUrl(),
                        true,
                        parsed
                );
            }
        }

        List<TimelineStepDto> synthesized = synthesizeTimeline(lesson);
        return new InstructorTimelineResponse(
                lesson.getId(),
                lesson.getTitle(),
                lesson.getAudioUrl(),
                false,
                synthesized
        );
    }

    @Transactional
    public InstructorTimelineResponse generateAndSaveTimeline(Long lessonId) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found"));

        String content = lesson.getMarkdownContent() != null ? lesson.getMarkdownContent().trim() : "";
        String prompt = """
                Create a 4-step synchronized animated teaching timeline for the lesson below.
                Lesson Title: %s
                Lesson Content:
                %s

                Return ONLY a valid JSON array of steps with this exact schema:
                [
                  {
                    "stepIndex": 0,
                    "title": "Short step heading",
                    "narration": "Clear 1-2 sentence spoken explanation for the AI instructor.",
                    "visualType": "CONCEPT_CARD | CODE_WALKTHROUGH | FLOWCHART | MEMORY_TRACE",
                    "visualPayload": {
                      "bullets": ["..."],
                      "codeLines": ["line 1", "line 2"],
                      "activeLine": 0,
                      "nodes": ["Step A", "Step B", "Step C"]
                    },
                    "durationMs": 5000,
                    "avatarCue": "EXPLAIN | POINT | THINK | CELEBRATE"
                  }
                ]
                """.formatted(lesson.getTitle(), content.length() > 3000 ? content.substring(0, 3000) : content);

        AiCompletionResponse aiResp = aiProvider.generate(new AiCompletionRequest(
                "You are CodeQuest AI Visual Instructor. Return strictly valid JSON array output.",
                prompt
        ));

        if (aiResp == null || !aiResp.success() || aiResp.content() == null || aiResp.content().isBlank()) {
            throw new AiUnavailableException(aiResp != null && aiResp.errorMessage() != null
                    ? aiResp.errorMessage()
                    : "AI Instructor generation is currently unavailable.");
        }

        String normalized = stripCodeFences(aiResp.content().trim());
        List<TimelineStepDto> parsed = parseStepsJson(normalized);
        if (parsed.isEmpty()) {
            parsed = synthesizeTimeline(lesson);
        }

        try {
            lesson.setInstructorTimelineJson(objectMapper.writeValueAsString(parsed));
            lessonRepository.save(lesson);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize instructor timeline");
        }

        return new InstructorTimelineResponse(
                lesson.getId(),
                lesson.getTitle(),
                lesson.getAudioUrl(),
                true,
                parsed
        );
    }

    private List<TimelineStepDto> parseStepsJson(String rawJson) {
        try {
            List<TimelineStepDto> steps = objectMapper.readValue(rawJson, new TypeReference<>() {});
            return steps != null ? steps : List.of();
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<TimelineStepDto> synthesizeTimeline(Lesson lesson) {
        List<TimelineStepDto> steps = new ArrayList<>();
        String raw = lesson.getMarkdownContent() != null ? lesson.getMarkdownContent().trim() : "";

        // Step 0: Concept introduction
        String introText = extractFirstParagraph(raw);
        steps.add(new TimelineStepDto(
                0,
                "Overview: " + lesson.getTitle(),
                "Welcome! In this lesson on " + lesson.getTitle() + ", let's build a clear mental model. " + introText,
                "CONCEPT_CARD",
                Map.of("bullets", List.of(
                        lesson.getTitle(),
                        introText.isBlank() ? "Core concept breakdown" : introText
                )),
                5500,
                "EXPLAIN"
        ));

        // Step 1+: Code walkthrough if a code block exists
        Matcher m = CODE_BLOCK_PATTERN.matcher(raw);
        int idx = 1;
        if (m.find()) {
            String[] lines = m.group(1).trim().split("\\R");
            List<String> codeLines = Arrays.stream(lines).limit(10).toList();
            steps.add(new TimelineStepDto(
                    idx++,
                    "Code Walkthrough",
                    "Watch how each line executes in order. Pay close attention to the highlighted statement.",
                    "CODE_WALKTHROUGH",
                    Map.of("codeLines", codeLines, "activeLine", 0),
                    6000,
                    "POINT"
            ));
            if (codeLines.size() > 1) {
                steps.add(new TimelineStepDto(
                        idx++,
                        "Step-by-Step Execution",
                        "As execution continues to the next line, notice how the program state updates cleanly.",
                        "CODE_WALKTHROUGH",
                        Map.of("codeLines", codeLines, "activeLine", Math.min(codeLines.size() - 1, 1)),
                        5500,
                        "THINK"
                ));
            }
        }

        // Final step: Visual flow summary
        steps.add(new TimelineStepDto(
                idx,
                "Key Takeaway Flow",
                "To summarize " + lesson.getTitle() + ": understand the inputs, trace each step carefully, and test your understanding in the quiz or playground!",
                "FLOWCHART",
                Map.of("nodes", List.of("Read Concept", "Trace Code", "Test in Playground")),
                5000,
                "CELEBRATE"
        ));

        return steps;
    }

    private String extractFirstParagraph(String markdown) {
        if (markdown.isBlank()) {
            return "";
        }
        String withoutCode = CODE_BLOCK_PATTERN.matcher(markdown).replaceAll("");
        for (String line : withoutCode.split("\\R")) {
            String cleaned = line.replaceAll("^#+\\s*", "").trim();
            if (!cleaned.isEmpty()) {
                return cleaned.length() > 180 ? cleaned.substring(0, 180) + "..." : cleaned;
            }
        }
        return "";
    }

    private String stripCodeFences(String text) {
        if (text.startsWith("```")) {
            int firstNl = text.indexOf('\n');
            int lastFence = text.lastIndexOf("```");
            if (firstNl > 0 && lastFence > firstNl) {
                return text.substring(firstNl + 1, lastFence).trim();
            }
        }
        return text;
    }
}
