package com.codequest.service;

import com.codequest.dto.PlaygroundDtos.*;
import com.codequest.entity.*;
import com.codequest.exception.ResourceNotFoundException;
import com.codequest.exception.SandboxSaturatedException;
import com.codequest.exception.SandboxUnavailableException;
import com.codequest.repository.CodeSubmissionRepository;
import com.codequest.repository.UserRepository;
import com.codequest.service.SandboxClient.SandboxExecutionResult;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

@Service
public class PlaygroundService {

    private static final int MAX_SOURCE_BYTES = 32 * 1024;
    private static final int MAX_STDIN_BYTES = 8 * 1024;
    private static final int MAX_OUTPUT_BYTES = 16 * 1024;
    private static final int MAX_TEST_CASES = 10;

    private final SandboxClient sandboxClient;
    private final CodeSubmissionRepository submissionRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final CircuitBreaker circuitBreaker;
    private final Bulkhead bulkhead;
    private final TimeLimiter timeLimiter;
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);

    public PlaygroundService(
            SandboxClient sandboxClient,
            CodeSubmissionRepository submissionRepository,
            UserRepository userRepository,
            ObjectMapper objectMapper,
            CircuitBreakerRegistry circuitBreakerRegistry,
            BulkheadRegistry bulkheadRegistry,
            TimeLimiterRegistry timeLimiterRegistry) {
        this.sandboxClient = sandboxClient;
        this.submissionRepository = submissionRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
        this.circuitBreaker = circuitBreakerRegistry.circuitBreaker("codeSandbox");
        this.bulkhead = bulkheadRegistry.bulkhead("codeSandbox");
        this.timeLimiter = timeLimiterRegistry.timeLimiter("codeSandbox");
    }

    @PreDestroy
    void shutdownExecutor() {
        scheduler.shutdownNow();
    }

    public PlaygroundRunResponse runCode(String userEmail, PlaygroundRunRequest request) {
        validateByteLimits(request);
        User user = userRepository.findByEmailIgnoreCase(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        List<TestCaseInput> testCases = request.testCases() == null ? List.of() : request.testCases();
        if (!testCases.isEmpty()) {
            return runWithTestCases(user, request, testCases);
        }
        return runSingle(user, request);
    }

    @Transactional(readOnly = true)
    public List<SubmissionSummaryDto> getMySubmissions(String userEmail) {
        User user = userRepository.findByEmailIgnoreCase(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        return submissionRepository.findTop20ByUserIdOrderByCreatedAtDescIdDesc(user.getId())
                .stream()
                .map(s -> new SubmissionSummaryDto(
                        s.getId(),
                        s.getLanguage(),
                        s.getStatus(),
                        s.isPassed(),
                        s.getExecutionMs(),
                        s.getCreatedAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public SubmissionDetailDto getSubmissionDetail(Long submissionId, String userEmail) {
        CodeSubmission submission = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Submission not found"));
        User currentUser = userRepository.findByEmailIgnoreCase(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        boolean isOwner = submission.getUser().getId().equals(currentUser.getId());
        boolean isAdmin = currentUser.getRole() == Role.ADMIN;
        if (!isOwner && !isAdmin) {
            throw new AccessDeniedException("You do not have permission to view this submission");
        }

        return new SubmissionDetailDto(
                submission.getId(),
                submission.getUser().getId(),
                submission.getLanguage(),
                submission.getSourceCode(),
                submission.getStdinInput(),
                submission.getExpectedOutput(),
                submission.getStdout(),
                submission.getStderr(),
                submission.getStatus(),
                submission.isPassed(),
                submission.getExecutionMs(),
                deserializeTestResults(submission.getTestResultsJson()),
                submission.getCreatedAt()
        );
    }

    private PlaygroundRunResponse runSingle(User user, PlaygroundRunRequest request) {
        String stdin = request.stdin() == null ? "" : request.stdin();
        SandboxExecutionResult result;
        try {
            result = invokeWithResilience(request.language(), request.sourceCode(), stdin);
        } catch (SandboxUnavailableException ex) {
            persistSubmission(user, request, stdin, request.expectedOutput(), "", "", SubmissionStatus.SANDBOX_UNAVAILABLE, false, 0, List.of());
            throw ex;
        }

        boolean passed = result.status() == SubmissionStatus.SUCCESS;
        if (request.expectedOutput() != null && result.status() == SubmissionStatus.SUCCESS) {
            passed = outputsMatch(result.stdout(), request.expectedOutput());
        }

        CodeSubmission saved = persistSubmission(
                user,
                request,
                stdin,
                request.expectedOutput(),
                result.stdout(),
                result.stderr(),
                result.status(),
                passed,
                result.executionMs(),
                List.of()
        );

        return new PlaygroundRunResponse(
                saved.getId(),
                result.status(),
                result.stdout(),
                result.stderr(),
                result.compileError(),
                result.executionMs(),
                passed,
                List.of()
        );
    }

    private PlaygroundRunResponse runWithTestCases(User user, PlaygroundRunRequest request, List<TestCaseInput> testCases) {
        List<TestCaseResultDto> results = new ArrayList<>();
        int totalMs = 0;
        boolean allPassed = true;
        SubmissionStatus overallStatus = SubmissionStatus.SUCCESS;
        String lastStdout = "";
        String lastStderr = "";
        String compileError = null;

        for (int i = 0; i < testCases.size(); i++) {
            TestCaseInput tc = testCases.get(i);
            String tcStdin = tc.stdin() == null ? "" : tc.stdin();

            SandboxExecutionResult res;
            try {
                res = invokeWithResilience(request.language(), request.sourceCode(), tcStdin);
            } catch (SandboxUnavailableException ex) {
                persistSubmission(user, request, request.stdin(), null, "", "", SubmissionStatus.SANDBOX_UNAVAILABLE, false, totalMs, results);
                throw ex;
            }

            totalMs += res.executionMs();
            lastStdout = res.stdout();
            lastStderr = res.stderr();

            boolean tcPassed = res.status() == SubmissionStatus.SUCCESS
                    && outputsMatch(res.stdout(), tc.expectedOutput());
            if (!tcPassed) {
                allPassed = false;
            }

            results.add(new TestCaseResultDto(
                    i + 1,
                    tcPassed,
                    tc.expectedOutput(),
                    res.stdout(),
                    res.stderr(),
                    res.status(),
                    res.executionMs()
            ));

            if (res.status() == SubmissionStatus.COMPILE_ERROR) {
                overallStatus = SubmissionStatus.COMPILE_ERROR;
                compileError = res.compileError();
                allPassed = false;
                break;
            }
            if (res.status() == SubmissionStatus.TIMEOUT && overallStatus == SubmissionStatus.SUCCESS) {
                overallStatus = SubmissionStatus.TIMEOUT;
            } else if (res.status() == SubmissionStatus.RUNTIME_ERROR && overallStatus == SubmissionStatus.SUCCESS) {
                overallStatus = SubmissionStatus.RUNTIME_ERROR;
            }
        }

        CodeSubmission saved = persistSubmission(
                user,
                request,
                request.stdin(),
                null,
                lastStdout,
                lastStderr,
                overallStatus,
                allPassed,
                totalMs,
                results
        );

        return new PlaygroundRunResponse(
                saved.getId(),
                overallStatus,
                lastStdout,
                lastStderr,
                compileError,
                totalMs,
                allPassed,
                results
        );
    }

    private SandboxExecutionResult invokeWithResilience(ProgrammingLanguage language, String sourceCode, String stdin) {
        Callable<SandboxExecutionResult> guardedCall = Bulkhead.decorateCallable(
                bulkhead,
                CircuitBreaker.decorateCallable(
                        circuitBreaker,
                        () -> sandboxClient.execute(language, sourceCode, stdin)
                )
        );

        try {
            return timeLimiter.executeFutureSupplier(
                    () -> CompletableFuture.supplyAsync(() -> {
                        try {
                            return guardedCall.call();
                        } catch (RuntimeException ex) {
                            throw ex;
                        } catch (Exception ex) {
                            throw new SandboxUnavailableException("Code execution failed.", ex);
                        }
                    }, scheduler)
            );
        } catch (CompletionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException runtimeEx) {
                throw runtimeEx;
            }
            throw new SandboxUnavailableException("Code sandbox unavailable.", cause);
        } catch (CallNotPermittedException ex) {
            throw new SandboxUnavailableException("Code sandbox circuit breaker is open. Please try again shortly.", ex);
        } catch (BulkheadFullException ex) {
            throw new SandboxSaturatedException("Too many concurrent code executions. Please retry shortly.");
        } catch (TimeoutException ex) {
            throw new SandboxUnavailableException("Code sandbox timed out waiting for execution.", ex);
        } catch (SandboxUnavailableException | SandboxSaturatedException | IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new SandboxUnavailableException("Code sandbox unavailable.", ex);
        }
    }

    private CodeSubmission persistSubmission(
            User user,
            PlaygroundRunRequest request,
            String stdin,
            String expectedOutput,
            String stdout,
            String stderr,
            SubmissionStatus status,
            boolean passed,
            int executionMs,
            List<TestCaseResultDto> testResults) {
        CodeSubmission submission = new CodeSubmission();
        submission.setUser(user);
        submission.setLanguage(request.language());
        submission.setSourceCode(request.sourceCode());
        submission.setStdinInput(stdin);
        submission.setExpectedOutput(expectedOutput);
        submission.setStdout(truncateToMaxBytes(stdout, MAX_OUTPUT_BYTES));
        submission.setStderr(truncateToMaxBytes(stderr, MAX_OUTPUT_BYTES));
        submission.setStatus(status);
        submission.setPassed(passed);
        submission.setExecutionMs(executionMs);
        submission.setTestResultsJson(serializeTestResults(testResults));
        return submissionRepository.save(submission);
    }

    private void validateByteLimits(PlaygroundRunRequest request) {
        if (request.sourceCode().getBytes(StandardCharsets.UTF_8).length > MAX_SOURCE_BYTES) {
            throw new IllegalArgumentException("sourceCode exceeds 32 KB UTF-8 limit");
        }
        if (request.stdin() != null && request.stdin().getBytes(StandardCharsets.UTF_8).length > MAX_STDIN_BYTES) {
            throw new IllegalArgumentException("stdin exceeds 8 KB UTF-8 limit");
        }
        if (request.testCases() != null) {
            if (request.testCases().size() > MAX_TEST_CASES) {
                throw new IllegalArgumentException("At most 10 test cases are allowed");
            }
            for (TestCaseInput tc : request.testCases()) {
                if (tc.stdin() != null && tc.stdin().getBytes(StandardCharsets.UTF_8).length > MAX_STDIN_BYTES) {
                    throw new IllegalArgumentException("Test case stdin exceeds 8 KB UTF-8 limit");
                }
            }
        }
    }

    /**
     * Explicit newline normalization: converts CRLF to LF and strips trailing newlines
     * without altering meaningful internal whitespace.
     */
    static boolean outputsMatch(String actual, String expected) {
        String normActual = normalizeOutput(actual);
        String normExpected = normalizeOutput(expected);
        return normActual.equals(normExpected);
    }

    private static String normalizeOutput(String value) {
        if (value == null) {
            return "";
        }
        String lf = value.replace("\r\n", "\n");
        return lf.replaceAll("\n+$", "");
    }

    private static String truncateToMaxBytes(String value, int maxBytes) {
        if (value == null) {
            return "";
        }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= maxBytes) {
            return value;
        }
        return new String(bytes, 0, maxBytes, StandardCharsets.UTF_8);
    }

    private String serializeTestResults(List<TestCaseResultDto> results) {
        if (results == null || results.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(results);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    private List<TestCaseResultDto> deserializeTestResults(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }
}
