package com.boke.kefusopsediment.api;

import com.boke.kefusopsediment.api.SessionManagementDtos.*;
import com.boke.kefusopsediment.service.SessionManagementService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sessions")
public class SessionManagementController {
    private final SessionManagementService service;

    public SessionManagementController(SessionManagementService service) { this.service = service; }

    @GetMapping
    public Page<SessionSummary> list(@RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size,
                                     @RequestParam(required = false) String gameProject,
                                     @RequestParam(required = false) String validity,
                                     @RequestParam(required = false) String keyword) {
        return service.list(PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createdAt")),
                gameProject, validity, keyword);
    }

    @GetMapping("/projects")
    public java.util.List<String> projects() { return service.projects(); }

    @GetMapping("/{id}")
    public SessionDetail detail(@PathVariable Long id) { return service.detail(id); }

    @PatchMapping("/{id}")
    public SessionSummary update(@PathVariable Long id, @Valid @RequestBody UpdateSessionRequest request) {
        return service.update(id, request);
    }

}
