package com.boke.kefusopsediment.api;

import com.boke.kefusopsediment.service.FeishuBaseService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/feishu-bases")
public class FeishuBaseController {
    private final FeishuBaseService service;
    public FeishuBaseController(FeishuBaseService service) { this.service = service; }

    @GetMapping public List<FeishuBaseService.SourceView> list() { return service.list(); }
    @GetMapping("/{id}") public FeishuBaseService.SourceDetail detail(@PathVariable Long id) { return service.detail(id); }
    @PostMapping public FeishuBaseService.SourceView add(@Valid @RequestBody AddRequest request) { return service.addAndSync(request.url()); }
    @PostMapping("/{id}/sync") public FeishuBaseService.SourceView sync(@PathVariable Long id) { return service.sync(id); }
    @DeleteMapping("/{id}") public FeishuBaseService.DeleteResult delete(@PathVariable Long id) { return service.delete(id); }
    public record AddRequest(@NotBlank String url) {}
}
