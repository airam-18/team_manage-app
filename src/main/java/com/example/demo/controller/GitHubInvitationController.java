package com.example.demo.controller;

import com.example.demo.model.Project;
import com.example.demo.model.Role;
import com.example.demo.model.User;
import com.example.demo.repository.TeamMemberRepository;
import com.example.demo.service.GitHubInvitationService;
import com.example.demo.service.ProjectAccessService;
import com.example.demo.service.ProjectInvitationMembershipService;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/github/projects")
public class GitHubInvitationController {
    public record InviteRequest(Long teamId, String login, String repoFullName, String permission) {}
    public record InviteResult(String login, String githubStatus) {}

    private final ProjectAccessService access;
    private final TeamMemberRepository teamMembers;
    private final GitHubInvitationService github;
    private final ProjectInvitationMembershipService membership;

    public GitHubInvitationController(ProjectAccessService access, TeamMemberRepository teamMembers,
                                      GitHubInvitationService github, ProjectInvitationMembershipService membership) {
        this.access = access;
        this.teamMembers = teamMembers;
        this.github = github;
        this.membership = membership;
    }

    @PostMapping("/{projectId}/invitations")
    public InviteResult invite(@PathVariable Long projectId, @RequestBody InviteRequest request,
                               @AuthenticationPrincipal OAuth2User principal) {
        User actor = access.current(principal);
        if (actor.getRole() != Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only app administrators can add project members");
        }
        Project project = access.requireVisible(projectId, actor);
        if (request.teamId() == null || !request.teamId().equals(project.getTeamId())
                || request.repoFullName() == null || !request.repoFullName().equals(project.getGithubRepo())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Project team or repository changed; refresh and try again");
        }
        if (request.login() == null || teamMembers.findByTeamIdAndLoginIgnoreCase(request.teamId(), request.login()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an existing team member");
        }
        var result = github.invite(project, actor, request.login(), request.permission());
        try {
            membership.add(projectId, request.teamId(), request.repoFullName(), result.login(), result.avatarUrl(), actor.getLogin());
        } catch (DataAccessException | TransactionException | ResponseStatusException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "GitHub access or an invitation may already exist, but app project membership was not saved; check GitHub and retry", e);
        }
        return new InviteResult(result.login(), result.status());
    }
}
