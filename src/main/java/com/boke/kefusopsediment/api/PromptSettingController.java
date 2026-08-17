package com.boke.kefusopsediment.api;

import com.boke.kefusopsediment.service.PromptSettingService;
import com.boke.kefusopsediment.service.PromptSettingService.PromptSettings;
import com.boke.kefusopsediment.service.PromptSettingService.PromptTemplateInput;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/prompt-settings")
public class PromptSettingController {
    private final PromptSettingService service;
    public PromptSettingController(PromptSettingService service) { this.service = service; }

    @GetMapping("/templates") public List<PromptSettings> templates() { return service.list(); }
    @PostMapping("/templates") public PromptSettings create(@RequestBody PromptTemplateInput input) { return service.create(input); }
    @PutMapping("/templates/{id}") public PromptSettings update(@PathVariable Long id, @RequestBody PromptTemplateInput input) { return service.update(id, input); }
    @PostMapping("/templates/{id}/activate") public PromptSettings activate(@PathVariable Long id) { return service.activate(id); }
}
