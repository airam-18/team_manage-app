package com.example.demo.controller;

import com.example.demo.model.User;
import com.example.demo.service.GitHubImportService;
import com.example.demo.service.ProjectAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class GitHubImportControllerTest {
    @Test
    void doesNotImportWhenProjectIsNotVisible() {
        GitHubImportService importer = mock(GitHubImportService.class);
        ProjectAccessService access = mock(ProjectAccessService.class);
        OAuth2User principal = mock(OAuth2User.class);
        User user = new User();
        when(access.current(principal)).thenReturn(user);
        when(access.requireVisible(1L, user)).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN));

        GitHubImportController controller = new GitHubImportController(importer, access);
        assertThrows(ResponseStatusException.class, () -> controller.importProject(1L,
                new GitHubImportController.ImportRequest("owner/repo", java.util.List.of()), principal));
        assertThrows(ResponseStatusException.class, () -> controller.collaborators(1L, principal));
        verifyNoInteractions(importer);
    }
}
