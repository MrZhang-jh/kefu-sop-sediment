package com.boke.kefusopsediment.api;

import com.boke.kefusopsediment.service.GameProjectAliasService;
import com.boke.kefusopsediment.service.GameProjectAliasService.ProjectAlias;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/game-project-aliases")
public class GameProjectAliasController {
    private final GameProjectAliasService service;

    public GameProjectAliasController(GameProjectAliasService service) { this.service = service; }

    @GetMapping
    public List<ProjectAlias> list() { return service.list(); }

    @PutMapping
    public ProjectAlias save(@RequestBody SaveAliasRequest request) {
        return service.save(request.aliasName(), request.standardName(), request.enabled() == null || request.enabled());
    }

    public record SaveAliasRequest(String aliasName, String standardName, Boolean enabled) {}
}
