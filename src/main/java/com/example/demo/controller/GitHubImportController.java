package com.example.demo.controller;

import com.example.demo.model.User;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.GitHubImportService;
import com.example.demo.service.GitHubImportService.ImportResult;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/github")
public class GitHubImportController {

    private final GitHubImportService importer;
    private final UserRepository users;

    public GitHubImportController(GitHubImportService importer, UserRepository users) {
        this.importer = importer;
        this.users = users;
    }

    /** Repositories the signed-in user can pick from. */
    @GetMapping("/repos")
    public List<String> repos(@AuthenticationPrincipal OAuth2User principal) {
        return importer.listRepos(current(principal));
    }

    @PostMapping("/projects/{projectId}/import")
    public ImportResult importProject(@PathVariable Long projectId, @AuthenticationPrincipal OAuth2User principal) {
        return importer.importProject(projectId, current(principal));
    }

    private User current(OAuth2User principal) {
        Long id = ((Number) principal.getAttribute("appUserId")).longValue();
        return users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }
}
