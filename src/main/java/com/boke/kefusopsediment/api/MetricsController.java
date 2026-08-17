package com.boke.kefusopsediment.api;

import com.boke.kefusopsediment.service.MetricsService;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class MetricsController {
    private final MetricsService service;
    public MetricsController(MetricsService service) { this.service = service; }

    @GetMapping("/metrics/overview")
    public Map<String, Object> overview() { return service.overview(); }

    @GetMapping("/metrics/cleaning")
    public Map<String, Object> cleaningOverview() { return service.cleaningOverview(); }

    @GetMapping("/metrics/questions")
    public Map<String, Object> questionOverview() { return service.questionOverview(); }

}
