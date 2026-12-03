package com.example.demo.controller;

import com.example.demo.model.Project;
import com.example.demo.model.Role;
import com.example.demo.model.TeamMember;
import com.example.demo.model.User;
import com.example.demo.repository.TeamMemberRepository;
import com.example.demo.service.GitHubInvitationService;
import com.example.demo.service.ProjectAccessService;
import com.example.demo.service.ProjectInvitationMembershipService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GitHubInvitationControllerTest {
    private final ProjectAccessService access = mock(ProjectAccessService.class);
    private final TeamMemberRepository teamMembers = mock(TeamMemberRepository.class);
    private final GitHubInvitationService github = mock(GitHubInvitationService.class);
    private final ProjectInvitationMembershipService membership = mock(ProjectInvitationMembershipService.class);
    private final GitHubInvitationController controller = new GitHubInvitationController(access, teamMembers, github, membership);
    private final OAuth2User principal = mock(OAuth2User.class);
    private final User actor = new User();
    private final Project project = new Project();
    private final GitHubInvitationController.InviteRequest request =
            new GitHubInvitationController.InviteRequest(2L, "alice", "owner/repo", "read");

    GitHubInvitationControllerTest() {
        actor.setRole(Role.ADMIN);
        actor.setLogin("admin");
        project.setTeamId(2L);
        project.setGithubRepo("owner/repo");
        when(access.current(principal)).thenReturn(actor);
        when(access.requireVisible(1L, actor)).thenReturn(project);
    }

    @Test
    void invitesOnlySelectedTeamMemberThenAddsThemToProject() {
        when(teamMembers.findByTeamIdAndLoginIgnoreCase(2L, "alice")).thenReturn(Optional.of(new TeamMember()));
        when(github.invite(project, actor, "alice", "read"))
                .thenReturn(new GitHubInvitationService.Result("Alice", "avatar", "invited"));
        var result = controller.invite(1L, request, principal);
        assertEquals("invited", result.githubStatus());
        verify(membership).add(1L, 2L, "owner/repo", "Alice", "avatar", "admin");
    }

    @Test
    void rejectsNonAdminAndStaleOrUnrelatedSelectionsBeforeGithub() {
        actor.setRole(Role.DEVELOPER);
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> controller.invite(1L, request, principal)).getStatusCode());
        actor.setRole(Role.ADMIN);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> controller.invite(1L, new GitHubInvitationController.InviteRequest(3L, "alice", "owner/repo", "read"), principal)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> controller.invite(1L, request, principal)).getStatusCode());
        verifyNoInteractions(github, membership);
    }

    @Test
    void explainsWhenGithubSucceededButProjectSaveFailed() {
        when(teamMembers.findByTeamIdAndLoginIgnoreCase(2L, "alice")).thenReturn(Optional.of(new TeamMember()));
        when(github.invite(project, actor, "alice", "read"))
                .thenReturn(new GitHubInvitationService.Result("Alice", null, "invited"));
        doThrow(new DataIntegrityViolationException("database failure")).when(membership)
                .add(1L, 2L, "owner/repo", "Alice", null, "admin");
        var error = assertThrows(ResponseStatusException.class, () -> controller.invite(1L, request, principal));
        assertTrue(error.getReason().contains("GitHub access or an invitation may already exist"));
    }

    @Test
    void doesNotAddProjectMembershipWhenGithubRejectsInvitation() {
        when(teamMembers.findByTeamIdAndLoginIgnoreCase(2L, "alice")).thenReturn(Optional.of(new TeamMember()));
        when(github.invite(project, actor, "alice", "read"))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub rejected the request"));
        assertThrows(ResponseStatusException.class, () -> controller.invite(1L, request, principal));
        verifyNoInteractions(membership);
    }
}
