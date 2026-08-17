package com.boke.kefusopsediment.api;

import com.boke.kefusopsediment.service.ClassificationEvaluationService;
import com.boke.kefusopsediment.service.ClassificationEvaluationService.EvaluationInput;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/classification-evaluations")
public class ClassificationEvaluationController {
    private final ClassificationEvaluationService service;

    public ClassificationEvaluationController(ClassificationEvaluationService service) { this.service = service; }

    @PostMapping
    public Map<String, Long> record(@RequestBody EvaluationInput input) { return Map.of("id", service.record(input)); }

    @GetMapping("/metrics")
    public Map<String, Object> metrics() { return service.metrics(); }
}
