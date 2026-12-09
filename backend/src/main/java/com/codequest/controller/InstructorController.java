package com.codequest.controller;

import com.codequest.dto.InstructorDtos.InstructorTimelineResponse;
import com.codequest.service.InstructorService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/instructor")
public class InstructorController {

    private final InstructorService instructorService;

    public InstructorController(InstructorService instructorService) {
        this.instructorService = instructorService;
    }

    @GetMapping("/lessons/{id}/timeline")
    public ResponseEntity<InstructorTimelineResponse> getTimeline(@PathVariable Long id) {
        return ResponseEntity.ok(instructorService.getTimeline(id));
    }

    @PostMapping("/lessons/{id}/generate")
    public ResponseEntity<InstructorTimelineResponse> generateTimeline(@PathVariable Long id) {
        return ResponseEntity.ok(instructorService.generateAndSaveTimeline(id));
    }
}
