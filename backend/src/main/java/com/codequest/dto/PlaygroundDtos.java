package com.codequest.dto;

import com.codequest.entity.ProgrammingLanguage;
import com.codequest.entity.SubmissionStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class PlaygroundDtos {

    private PlaygroundDtos() {}

    public record TestCaseInput(
            @Size(max = 8192, message = "Test case stdin exceeds 8 KB limit")
            String stdin,

            @NotNull(message = "expectedOutput is required for each test case")
            @Size(max = 16384, message = "Test case expectedOutput exceeds 16 KB limit")
            String expectedOutput
    ) {}

    public record PlaygroundRunRequest(
            @NotNull(message = "language is required (PYTHON or JAVA)")
            ProgrammingLanguage language,

            @NotBlank(message = "sourceCode is required")
            @Size(max = 32768, message = "sourceCode exceeds 32 KB limit")
            String sourceCode,

            @Size(max = 8192, message = "stdin exceeds 8 KB limit")
            String stdin,

            @Size(max = 16384, message = "expectedOutput exceeds 16 KB limit")
            String expectedOutput,

            @Size(max = 10, message = "At most 10 test cases are allowed")
            List<@Valid TestCaseInput> testCases
    ) {}

    public record TestCaseResultDto(
            int index,
            boolean passed,
            String expectedOutput,
            String actualOutput,
            String stderr,
            SubmissionStatus status,
            int executionMs
    ) {}

    public record PlaygroundRunResponse(
            Long submissionId,
            SubmissionStatus status,
            String stdout,
            String stderr,
            String compileError,
            int executionMs,
            boolean passed,
            List<TestCaseResultDto> testResults
    ) {}

    public record SubmissionSummaryDto(
            Long id,
            ProgrammingLanguage language,
            SubmissionStatus status,
            boolean passed,
            Integer executionMs,
            Instant createdAt
    ) {}

    public record SubmissionDetailDto(
            Long id,
            Long userId,
            ProgrammingLanguage language,
            String sourceCode,
            String stdinInput,
            String expectedOutput,
            String stdout,
            String stderr,
            SubmissionStatus status,
            boolean passed,
            Integer executionMs,
            List<TestCaseResultDto> testResults,
            Instant createdAt
    ) {}
}
