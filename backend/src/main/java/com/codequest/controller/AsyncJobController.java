package com.codequest.controller;

import com.codequest.dto.AsyncJobResponse;
import com.codequest.dto.CreateJobRequest;
import com.codequest.service.AsyncJobService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/jobs")
public class AsyncJobController {

    private final AsyncJobService asyncJobService;

    public AsyncJobController(AsyncJobService asyncJobService) {
        this.asyncJobService = asyncJobService;
    }

    @PostMapping
    public ResponseEntity<AsyncJobResponse> enqueueJob(
            @Valid @RequestBody CreateJobRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(asyncJobService.enqueue(authentication.getName(), request));
    }

    @GetMapping
    public ResponseEntity<List<AsyncJobResponse>> listMyJobs(Authentication authentication) {
        return ResponseEntity.ok(asyncJobService.listUserJobs(authentication.getName()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AsyncJobResponse> getJob(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(asyncJobService.getJob(id, authentication.getName()));
    }

    @PostMapping("/{id}/retry")
    public ResponseEntity<AsyncJobResponse> retryJob(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(asyncJobService.retryJob(id, authentication.getName()));
    }
}
