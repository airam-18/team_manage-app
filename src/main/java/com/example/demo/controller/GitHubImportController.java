package com.example.demo.controller;

import com.example.demo.model.User;
import com.example.demo.service.GitHubImportService;
import com.example.demo.service.GitHubImportService.ImportResult;
import com.example.demo.service.ProjectAccessService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/github")
public class GitHubImportController {

    public record ImportRequest(String repoFullName, List<Long> collaboratorIds) {}
    private final GitHubImportService importer;
    private final ProjectAccessService access;

    public GitHubImportController(GitHubImportService importer, ProjectAccessService access) {
        this.importer = importer;
        this.access = access;
    }

    /** Repositories the signed-in user can pick from. */
    @GetMapping("/repos")
    public List<String> repos(@AuthenticationPrincipal OAuth2User principal) {
        return importer.listRepos(current(principal));
    }

    @GetMapping("/projects/{projectId}/collaborators")
    public GitHubImportService.CollaboratorPreview collaborators(@PathVariable Long projectId,
                                                                  @AuthenticationPrincipal OAuth2User principal) {
        User user = current(principal);
        access.requireVisible(projectId, user);
        return importer.previewCollaborators(projectId, user);
    }

    @PostMapping("/projects/{projectId}/import")
    public ImportResult importProject(@PathVariable Long projectId, @RequestBody ImportRequest request,
                                      @AuthenticationPrincipal OAuth2User principal) {
        User user = current(principal);
        access.requireVisible(projectId, user);
        return importer.importProject(projectId, user, request.repoFullName(), request.collaboratorIds());
    }

    private User current(OAuth2User principal) {
        return access.current(principal);
    }
}
