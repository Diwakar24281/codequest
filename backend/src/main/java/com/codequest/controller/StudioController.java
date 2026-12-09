package com.codequest.controller;

import com.codequest.dto.AsyncJobResponse;
import com.codequest.dto.StudioDtos.*;
import com.codequest.service.StudioService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/studio")
public class StudioController {

    private final StudioService studioService;

    public StudioController(StudioService studioService) {
        this.studioService = studioService;
    }

    @GetMapping("/sources")
    public ResponseEntity<List<StudioSourceSummaryDto>> listSources(Authentication authentication) {
        return ResponseEntity.ok(studioService.listSources(authentication.getName()));
    }

    @GetMapping("/sources/{id}")
    public ResponseEntity<StudioSourceDetailDto> getSource(
            @PathVariable Long id,
            Authentication authentication) {
        return ResponseEntity.ok(studioService.getSource(id, authentication.getName()));
    }

    @PostMapping("/sources/text")
    public ResponseEntity<StudioSourceDetailDto> createTextSource(
            @Valid @RequestBody CreateTextSourceRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(studioService.createTextSource(authentication.getName(), request));
    }

    @PostMapping(value = "/sources/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<StudioSourceDetailDto> createUploadSource(
            @RequestParam(value = "title", required = false) String title,
            @RequestPart("file") MultipartFile file,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(studioService.createUploadSource(authentication.getName(), title, file));
    }

    @PostMapping("/sources/url")
    public ResponseEntity<StudioSourceDetailDto> createUrlSource(
            @Valid @RequestBody CreateUrlSourceRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(studioService.createUrlSource(authentication.getName(), request));
    }

    @PostMapping("/sources/{id}/generate")
    public ResponseEntity<AsyncJobResponse> generateMaterials(
            @PathVariable Long id,
            @Valid @RequestBody GenerateMaterialsRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(studioService.enqueueGeneration(id, authentication.getName(), request));
    }

    @GetMapping("/materials/{id}")
    public ResponseEntity<GeneratedMaterialDetailDto> getMaterial(
            @PathVariable Long id,
            Authentication authentication) {
        return ResponseEntity.ok(studioService.getMaterial(id, authentication.getName()));
    }

    @DeleteMapping("/sources/{id}")
    public ResponseEntity<Void> deleteSource(
            @PathVariable Long id,
            Authentication authentication) {
        studioService.deleteSource(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }
}
