package com.boke.kefusopsediment.api;

import com.boke.kefusopsediment.service.QuestionClassificationService;
import com.boke.kefusopsediment.service.QuestionClassificationService.ClassificationResult;
import com.boke.kefusopsediment.service.QuestionClassificationService.QuestionPage;
import com.boke.kefusopsediment.service.QuestionClassificationService.QuestionDetail;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1/questions")
public class QuestionController {
    private final QuestionClassificationService service;

    public QuestionController(QuestionClassificationService service) { this.service = service; }

    @GetMapping
    public QuestionPage list(@RequestParam(defaultValue = "0") int page,
                             @RequestParam(defaultValue = "20") int size,
                             @RequestParam(required = false) String gameProject) {
        return service.list(page, size, gameProject);
    }

    @GetMapping("/projects")
    public java.util.List<String> projects() { return service.projects(); }

    @GetMapping("/classification-jobs")
    public java.util.List<QuestionClassificationService.ClassificationJobView> jobs(
            @RequestParam(defaultValue = "20") int limit) {
        return service.jobs(limit);
    }

    @GetMapping("/{id}")
    public QuestionDetail detail(@PathVariable Long id,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size) {
        return service.detail(id, page, size);
    }

    @PostMapping("/classify")
    public ClassificationResult classify(@RequestBody(required = false) ClassifyRequest request) {
        return service.classify(request == null || request.limit() == null ? 20 : request.limit(),
                request == null ? null : request.gameProject());
    }

    @PatchMapping("/{id}")
    public QuestionClassificationService.QuestionView update(@PathVariable Long id,
                                                              @RequestBody UpdateQuestionRequest request) {
        return service.updateQuestion(id, new QuestionClassificationService.UpdateQuestionCommand(
                request.categoryPath(), request.standardQuestion(), request.standardAnswer()));
    }

    @GetMapping(value = "/export", produces = "text/markdown;charset=UTF-8")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String gameProject) {
        String filename = (gameProject == null || gameProject.isBlank() ? "全部项目" : gameProject.trim()) + "-SOP问题库.md";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build());
        headers.setContentType(new MediaType("text", "markdown", StandardCharsets.UTF_8));
        return ResponseEntity.ok().headers(headers).body(service.exportMarkdown(gameProject).getBytes(StandardCharsets.UTF_8));
    }

    public record ClassifyRequest(Integer limit, String gameProject) {}
    public record UpdateQuestionRequest(String categoryPath, String standardQuestion, String standardAnswer) {}
}
