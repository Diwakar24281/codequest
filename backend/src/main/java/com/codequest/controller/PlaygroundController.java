package com.codequest.controller;

import com.codequest.dto.PlaygroundDtos.PlaygroundRunRequest;
import com.codequest.dto.PlaygroundDtos.PlaygroundRunResponse;
import com.codequest.dto.PlaygroundDtos.SubmissionDetailDto;
import com.codequest.dto.PlaygroundDtos.SubmissionSummaryDto;
import com.codequest.service.PlaygroundService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/playground")
public class PlaygroundController {

    private final PlaygroundService playgroundService;

    public PlaygroundController(PlaygroundService playgroundService) {
        this.playgroundService = playgroundService;
    }

    @PostMapping("/run")
    public ResponseEntity<PlaygroundRunResponse> runCode(
            @Valid @RequestBody PlaygroundRunRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(playgroundService.runCode(authentication.getName(), request));
    }

    @GetMapping("/submissions")
    public ResponseEntity<List<SubmissionSummaryDto>> getSubmissions(Authentication authentication) {
        return ResponseEntity.ok(playgroundService.getMySubmissions(authentication.getName()));
    }

    @GetMapping("/submissions/{id}")
    public ResponseEntity<SubmissionDetailDto> getSubmissionDetail(
            @PathVariable Long id,
            Authentication authentication) {
        return ResponseEntity.ok(playgroundService.getSubmissionDetail(id, authentication.getName()));
    }
}
