package com.example.demo.service;

import com.example.demo.model.Project;
import com.example.demo.model.ProjectMember;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TeamMemberRepository;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProjectInvitationMembershipService {
    private final ProjectRepository projects;
    private final ProjectMemberRepository members;
    private final TeamMemberRepository teamMembers;
    private final ActivityService activity;

    public ProjectInvitationMembershipService(ProjectRepository projects, ProjectMemberRepository members,
                                              TeamMemberRepository teamMembers, ActivityService activity) {
        this.projects = projects;
        this.members = members;
        this.teamMembers = teamMembers;
        this.activity = activity;
    }

    @Transactional
    public void add(Long projectId, Long teamId, String expectedRepo, String login, String avatarUrl, String actor) {
        Project project = projects.findById(projectId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.CONFLICT, "Project no longer exists"));
        if (!Objects.equals(teamId, project.getTeamId()) || !Objects.equals(expectedRepo, project.getGithubRepo())
                || teamMembers.findByTeamIdAndLoginIgnoreCase(teamId, login).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Project, repository or team member changed");
        }
        if (members.findByProjectIdAndLoginIgnoreCase(projectId, login).isPresent()) return;
        ProjectMember member = new ProjectMember();
        member.setProjectId(projectId);
        member.setLogin(login);
        member.setAvatarUrl(avatarUrl);
        members.save(member);
        activity.record(projectId, null, actor, "MEMBER_ADDED", "Added " + login + " to the project");
    }
}
