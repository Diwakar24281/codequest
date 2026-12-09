package com.codequest.service;

import com.codequest.ai.AiCompletionRequest;
import com.codequest.ai.AiCompletionResponse;
import com.codequest.ai.AiProvider;
import com.codequest.dto.TutorDtos.*;
import com.codequest.entity.*;
import com.codequest.exception.AiSaturatedException;
import com.codequest.exception.AiUnavailableException;
import com.codequest.exception.ResourceNotFoundException;
import com.codequest.repository.GeneratedMaterialRepository;
import com.codequest.repository.LessonRepository;
import com.codequest.repository.SourceReferenceRepository;
import com.codequest.repository.TutorConversationRepository;
import com.codequest.repository.TutorMessageRepository;
import com.codequest.repository.UserRepository;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.timelimiter.TimeLimiter;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import jakarta.annotation.PreDestroy;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.*;

@Service
public class AiTutorService {

    private static final int MAX_LESSON_EXCERPT_CHARS = 2500;
    private static final int MAX_HISTORY_MESSAGES = 10;
    private static final int MAX_HISTORY_CHARS = 6000;
    private static final int MAX_CODE_CONTEXT_CHARS = 12000;

    private static final String SYSTEM_PROMPT = """
            You are CodeQuest AI Tutor, a patient and precise programming mentor.
            Help the student understand concepts step by step using the provided lesson context,
            conversation history, and any attached code snippet or output.
            Give clear explanations, point out subtle bugs or edge cases, and prefer guiding hints
            before giving away complete solutions unless the student explicitly asks for an example.
            Never fabricate code execution output that was not provided.
            """;

    private final AiProvider aiProvider;
    private final TutorConversationRepository conversationRepository;
    private final TutorMessageRepository messageRepository;
    private final LessonRepository lessonRepository;
    private final GeneratedMaterialRepository materialRepository;
    private final SourceReferenceRepository referenceRepository;
    private final UserRepository userRepository;
    private final CircuitBreaker circuitBreaker;
    private final Bulkhead bulkhead;
    private final TimeLimiter timeLimiter;
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
    private final ExecutorService executor = Executors.newCachedThreadPool();

    public AiTutorService(
            AiProvider aiProvider,
            TutorConversationRepository conversationRepository,
            TutorMessageRepository messageRepository,
            LessonRepository lessonRepository,
            GeneratedMaterialRepository materialRepository,
            SourceReferenceRepository referenceRepository,
            UserRepository userRepository,
            CircuitBreakerRegistry circuitBreakerRegistry,
            BulkheadRegistry bulkheadRegistry,
            TimeLimiterRegistry timeLimiterRegistry) {
        this.aiProvider = aiProvider;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.lessonRepository = lessonRepository;
        this.materialRepository = materialRepository;
        this.referenceRepository = referenceRepository;
        this.userRepository = userRepository;
        this.circuitBreaker = circuitBreakerRegistry.circuitBreaker("aiTutor");
        this.bulkhead = bulkheadRegistry.bulkhead("aiTutor");
        this.timeLimiter = timeLimiterRegistry.timeLimiter("aiTutor");
    }

    @PreDestroy
    public void shutdown() {
        scheduler.shutdownNow();
        executor.shutdownNow();
    }

    @Transactional(readOnly = true)
    public List<ConversationSummaryDto> listConversations(String email) {
        User user = getUserByEmail(email);
        return conversationRepository.findByUserIdOrderByCreatedAtDescIdDesc(user.getId())
                .stream()
                .map(c -> new ConversationSummaryDto(
                        c.getId(),
                        c.getLessonId(),
                        c.getMaterialId(),
                        c.getTitle(),
                        c.getCreatedAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public ConversationDetailDto getConversation(Long conversationId, String email) {
        User user = getUserByEmail(email);
        TutorConversation conversation = getConversationOrThrow(conversationId);
        enforceReadAccess(conversation, user);

        String lessonTitle = resolveLessonTitle(conversation.getLessonId());
        List<TutorMessageDto> messages = messageRepository
                .findByConversationIdOrderByCreatedAtAscIdAsc(conversation.getId())
                .stream()
                .map(this::toMessageDto)
                .toList();

        return new ConversationDetailDto(
                conversation.getId(),
                conversation.getLessonId(),
                lessonTitle,
                conversation.getMaterialId(),
                conversation.getTitle(),
                conversation.getCreatedAt(),
                messages
        );
    }

    @Transactional
    public ConversationDetailDto createConversation(String email, CreateConversationRequest request) {
        User user = getUserByEmail(email);
        Lesson lesson = request.lessonId() != null ? getLessonOrThrow(request.lessonId()) : null;
        GeneratedMaterial material = request.materialId() != null ? getAccessibleMaterialOrThrow(request.materialId(), user) : null;
        List<SourceReference> refs = material != null ? referenceRepository.findByMaterialIdOrderByIdAsc(material.getId()) : List.of();
        String cleanMessage = normalizeRequiredText(request.message(), "Message is required");
        String cleanCodeContext = normalizeCodeContext(request.codeContext());

        String prompt = buildPrompt(lesson, material, refs, List.of(), cleanMessage, cleanCodeContext);
        AiCompletionResponse aiResponse = invokeAiProtected(new AiCompletionRequest(SYSTEM_PROMPT, prompt));

        TutorConversation conversation = new TutorConversation();
        conversation.setUser(user);
        conversation.setLessonId(lesson != null ? lesson.getId() : null);
        conversation.setMaterialId(material != null ? material.getId() : null);
        conversation.setTitle(deriveTitle(request.title(), lesson, material, cleanMessage));
        conversation = conversationRepository.save(conversation);

        TutorMessage userMsg = saveMessage(conversation, TutorSender.USER, cleanMessage, cleanCodeContext);
        TutorMessage assistantMsg = saveMessage(conversation, TutorSender.ASSISTANT, aiResponse.content(), null);

        return new ConversationDetailDto(
                conversation.getId(),
                conversation.getLessonId(),
                lesson != null ? lesson.getTitle() : null,
                conversation.getMaterialId(),
                conversation.getTitle(),
                conversation.getCreatedAt(),
                List.of(toMessageDto(userMsg), toMessageDto(assistantMsg))
        );
    }

    @Transactional
    public SendMessageResponse sendMessage(Long conversationId, String email, SendMessageRequest request) {
        User user = getUserByEmail(email);
        TutorConversation conversation = getConversationOrThrow(conversationId);
        enforceOwnerAccess(conversation, user);

        String cleanMessage = normalizeRequiredText(request.message(), "Message is required");
        String cleanCodeContext = normalizeCodeContext(request.codeContext());

        Lesson lesson = conversation.getLessonId() != null
                ? lessonRepository.findById(conversation.getLessonId()).orElse(null)
                : null;
        GeneratedMaterial material = conversation.getMaterialId() != null
                ? materialRepository.findById(conversation.getMaterialId()).orElse(null)
                : null;
        List<SourceReference> refs = material != null
                ? referenceRepository.findByMaterialIdOrderByIdAsc(material.getId())
                : List.of();
        List<TutorMessage> history = messageRepository.findByConversationIdOrderByCreatedAtAscIdAsc(conversation.getId());

        String prompt = buildPrompt(lesson, material, refs, history, cleanMessage, cleanCodeContext);
        AiCompletionResponse aiResponse = invokeAiProtected(new AiCompletionRequest(SYSTEM_PROMPT, prompt));

        TutorMessage userMsg = saveMessage(conversation, TutorSender.USER, cleanMessage, cleanCodeContext);
        TutorMessage assistantMsg = saveMessage(conversation, TutorSender.ASSISTANT, aiResponse.content(), null);

        return new SendMessageResponse(
                conversation.getId(),
                toMessageDto(userMsg),
                toMessageDto(assistantMsg),
                aiResponse.provider(),
                aiResponse.model()
        );
    }

    @Transactional
    public void deleteConversation(Long conversationId, String email) {
        User user = getUserByEmail(email);
        TutorConversation conversation = getConversationOrThrow(conversationId);
        enforceOwnerAccess(conversation, user);
        conversationRepository.delete(conversation);
    }

    private AiCompletionResponse invokeAiProtected(AiCompletionRequest aiRequest) {
        Callable<AiCompletionResponse> call = () -> {
            AiCompletionResponse response = aiProvider.generate(aiRequest);
            if (response == null || !response.success() || response.content() == null || response.content().isBlank()) {
                String reason = response != null && response.errorMessage() != null
                        ? response.errorMessage()
                        : "AI Tutor is currently unavailable.";
                throw new AiUnavailableException(reason);
            }
            return response;
        };

        Callable<AiCompletionResponse> decorated = Bulkhead.decorateCallable(
                bulkhead,
                CircuitBreaker.decorateCallable(circuitBreaker, () ->
                        timeLimiter.executeFutureSupplier(() -> CompletableFuture.supplyAsync(() -> {
                            try {
                                return call.call();
                            } catch (RuntimeException ex) {
                                throw ex;
                            } catch (Exception ex) {
                                throw new AiUnavailableException("AI Tutor request failed.");
                            }
                        }, executor))
                )
        );

        try {
            return decorated.call();
        } catch (BulkheadFullException ex) {
            throw new AiSaturatedException("AI Tutor is busy handling other requests. Please retry shortly.");
        } catch (CallNotPermittedException ex) {
            throw new AiUnavailableException("AI Tutor is temporarily unavailable due to recent errors. Please try again shortly.");
        } catch (TimeoutException ex) {
            throw new AiUnavailableException("AI Tutor timed out while generating a response.");
        } catch (AiUnavailableException | AiSaturatedException ex) {
            throw ex;
        } catch (CompletionException ex) {
            if (ex.getCause() instanceof AiUnavailableException aue) {
                throw aue;
            }
            if (ex.getCause() instanceof TimeoutException) {
                throw new AiUnavailableException("AI Tutor timed out while generating a response.");
            }
            throw new AiUnavailableException("AI Tutor is currently unavailable.");
        } catch (Exception ex) {
            throw new AiUnavailableException("AI Tutor is currently unavailable.");
        }
    }

    private String buildPrompt(
            Lesson lesson,
            GeneratedMaterial material,
            List<SourceReference> refs,
            List<TutorMessage> history,
            String currentMessage,
            String codeContext) {
        StringBuilder sb = new StringBuilder();

        if (lesson != null) {
            sb.append("### Lesson Context\n");
            sb.append("Title: ").append(lesson.getTitle()).append('\n');
            if (lesson.getMarkdownContent() != null && !lesson.getMarkdownContent().isBlank()) {
                String excerpt = truncate(lesson.getMarkdownContent().trim(), MAX_LESSON_EXCERPT_CHARS);
                sb.append("Content Excerpt:\n").append(excerpt).append("\n\n");
            } else {
                sb.append('\n');
            }
        }

        if (material != null) {
            sb.append("### Studio Material Context\n");
            sb.append("Title: ").append(material.getTitle())
                    .append(" (").append(material.getMaterialType().name()).append(")\n");
            sb.append("Material Content:\n")
                    .append(truncate(material.getContentJson(), MAX_LESSON_EXCERPT_CHARS))
                    .append("\n");
            if (refs != null && !refs.isEmpty()) {
                sb.append("Source References:\n");
                for (SourceReference ref : refs) {
                    sb.append("- ").append(ref.getSectionLabel())
                            .append(" (").append(ref.getCitationSpan()).append("): ")
                            .append(truncate(ref.getExcerptText(), 350)).append('\n');
                }
            }
            sb.append('\n');
        }

        if (!history.isEmpty()) {
            int startIdx = Math.max(0, history.size() - MAX_HISTORY_MESSAGES);
            StringBuilder historyBlock = new StringBuilder("### Recent Conversation History\n");
            int usedChars = 0;
            for (int i = startIdx; i < history.size(); i++) {
                TutorMessage msg = history.get(i);
                String speaker = msg.getSender() == TutorSender.USER ? "Student" : "Tutor";
                String entry = speaker + ": " + msg.getMessageText().trim() + "\n";
                if (msg.getCodeContext() != null && !msg.getCodeContext().isBlank()) {
                    entry += "[Attached Code/Output]\n```\n" + truncate(msg.getCodeContext(), 1500) + "\n```\n";
                }
                if (usedChars + entry.length() > MAX_HISTORY_CHARS) {
                    break;
                }
                historyBlock.append(entry);
                usedChars += entry.length();
            }
            sb.append(historyBlock).append('\n');
        }

        sb.append("### Current Student Question\n");
        sb.append(currentMessage).append('\n');
        if (codeContext != null && !codeContext.isBlank()) {
            sb.append("\n### Attached Code / Execution Context\n```\n")
                    .append(codeContext)
                    .append("\n```\n");
        }
        return sb.toString();
    }

    private TutorMessage saveMessage(TutorConversation conversation, TutorSender sender, String text, String codeContext) {
        TutorMessage msg = new TutorMessage();
        msg.setConversation(conversation);
        msg.setSender(sender);
        msg.setMessageText(text);
        msg.setCodeContext(codeContext);
        return messageRepository.save(msg);
    }

    private TutorMessageDto toMessageDto(TutorMessage msg) {
        return new TutorMessageDto(
                msg.getId(),
                msg.getSender(),
                msg.getMessageText(),
                msg.getCodeContext(),
                msg.getCreatedAt()
        );
    }

    private User getUserByEmail(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private TutorConversation getConversationOrThrow(Long id) {
        return conversationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tutor conversation not found"));
    }

    private Lesson getLessonOrThrow(Long lessonId) {
        return lessonRepository.findById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found"));
    }

    private GeneratedMaterial getAccessibleMaterialOrThrow(Long materialId, User user) {
        GeneratedMaterial material = materialRepository.findById(materialId)
                .orElseThrow(() -> new ResourceNotFoundException("Generated material not found"));
        boolean isOwner = material.getSource().getUser().getId().equals(user.getId());
        if (!isOwner && user.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("You do not have permission to reference this material");
        }
        return material;
    }

    private String resolveLessonTitle(Long lessonId) {
        if (lessonId == null) {
            return null;
        }
        return lessonRepository.findById(lessonId).map(Lesson::getTitle).orElse(null);
    }

    private void enforceReadAccess(TutorConversation conversation, User user) {
        boolean isOwner = conversation.getUser().getId().equals(user.getId());
        if (!isOwner && user.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("You do not have permission to view this conversation");
        }
    }

    private void enforceOwnerAccess(TutorConversation conversation, User user) {
        if (!conversation.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("You do not have permission to modify this conversation");
        }
    }

    private String deriveTitle(String requestedTitle, Lesson lesson, GeneratedMaterial material, String message) {
        if (requestedTitle != null && !requestedTitle.isBlank()) {
            return truncate(requestedTitle.trim().replaceAll("\\s+", " "), 200);
        }
        String cleanMsg = message.replaceAll("\\s+", " ").trim();
        String prefix = lesson != null
                ? lesson.getTitle() + ": "
                : (material != null ? material.getTitle() + ": " : "");
        return truncate(prefix + cleanMsg, 80);
    }

    private String normalizeRequiredText(String value, String errorMessage) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(errorMessage);
        }
        return value.trim();
    }

    private String normalizeCodeContext(String codeContext) {
        if (codeContext == null || codeContext.isBlank()) {
            return null;
        }
        return truncate(codeContext.trim(), MAX_CODE_CONTEXT_CHARS);
    }

    private String truncate(String text, int maxChars) {
        if (text == null || text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, maxChars) + "...";
    }
}
