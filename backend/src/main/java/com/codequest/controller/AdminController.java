package com.codequest.controller;

import com.codequest.dto.AdminDtos.*;
import com.codequest.entity.JobStatus;
import com.codequest.entity.Role;
import com.codequest.service.AdminOperationsService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminOperationsService adminOperationsService;

    public AdminController(AdminOperationsService adminOperationsService) {
        this.adminOperationsService = adminOperationsService;
    }

    @GetMapping("/summary")
    public ResponseEntity<AdminSummaryResponse> getSummary() {
        return ResponseEntity.ok(adminOperationsService.getSummary());
    }

    @GetMapping("/users")
    public ResponseEntity<List<AdminUserDto>> listUsers() {
        return ResponseEntity.ok(adminOperationsService.listUsers());
    }

    @PatchMapping("/users/{id}/enabled")
    public ResponseEntity<AdminUserDto> setUserEnabled(
            @PathVariable Long id,
            @RequestParam boolean enabled,
            Authentication authentication) {
        return ResponseEntity.ok(adminOperationsService.setUserEnabled(id, enabled, authentication.getName()));
    }

    @PatchMapping("/users/{id}/role")
    public ResponseEntity<AdminUserDto> setUserRole(
            @PathVariable Long id,
            @RequestParam Role role,
            Authentication authentication) {
        return ResponseEntity.ok(adminOperationsService.setUserRole(id, role, authentication.getName()));
    }

    @GetMapping("/jobs")
    public ResponseEntity<List<AdminJobDto>> listJobs(@RequestParam(required = false) JobStatus status) {
        return ResponseEntity.ok(adminOperationsService.listJobs(status));
    }

    @PostMapping("/jobs/{id}/retry")
    public ResponseEntity<AdminJobDto> retryJob(@PathVariable Long id) {
        return ResponseEntity.ok(adminOperationsService.retryJob(id));
    }

    @GetMapping("/submissions")
    public ResponseEntity<List<AdminSubmissionDto>> listSubmissions() {
        return ResponseEntity.ok(adminOperationsService.listRecentSubmissions());
    }

    @GetMapping("/studio/sources")
    public ResponseEntity<List<AdminStudioSourceDto>> listStudioSources() {
        return ResponseEntity.ok(adminOperationsService.listRecentStudioSources());
    }

    @PostMapping("/circuit-breakers/{name}/reset")
    public ResponseEntity<Map<String, String>> resetCircuitBreaker(@PathVariable String name) {
        return ResponseEntity.ok(adminOperationsService.resetCircuitBreaker(name));
    }
}
