package com.example.demo.service;

import com.example.demo.model.Project;
import com.example.demo.model.ProjectMember;
import com.example.demo.model.Role;
import com.example.demo.model.TeamMember;
import com.example.demo.model.User;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TeamMemberRepository;
import java.util.HashSet;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TeamAccessService {
    private final TeamMemberRepository teamMembers;
    private final ProjectMemberRepository projectMembers;
    private final ProjectRepository projects;

    public TeamAccessService(TeamMemberRepository teamMembers, ProjectMemberRepository projectMembers,
                             ProjectRepository projects) {
        this.teamMembers = teamMembers;
        this.projectMembers = projectMembers;
        this.projects = projects;
    }

    public Set<Long> visibleTeamIds(User user) {
        Set<Long> ids = new HashSet<>();
        teamMembers.findByLoginIgnoreCase(user.getLogin()).stream()
                .map(TeamMember::getTeamId).forEach(ids::add);
        var projectIds = projectMembers.findByLoginIgnoreCase(user.getLogin()).stream()
                .map(ProjectMember::getProjectId).toList();
        if (!projectIds.isEmpty()) {
            projects.findAllById(projectIds).stream().map(Project::getTeamId)
                    .filter(id -> id != null).forEach(ids::add);
        }
        return ids;
    }

    public void requireVisible(Long teamId, User user) {
        if (user.getRole() != Role.ADMIN && !visibleTeamIds(user).contains(teamId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not a team or linked project member");
        }
    }
}
