package com.example.demo.service;

import com.example.demo.model.Project;
import com.example.demo.model.ProjectMember;
import com.example.demo.model.TeamMember;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TeamMemberRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectInvitationMembershipServiceTest {
    @Test
    void addsOnlySelectedProjectMembershipAndDoesNotDuplicateExistingMember() {
        ProjectRepository projects = mock(ProjectRepository.class);
        ProjectMemberRepository members = mock(ProjectMemberRepository.class);
        TeamMemberRepository teams = mock(TeamMemberRepository.class);
        ActivityService activity = mock(ActivityService.class);
        Project project = new Project();
        project.setTeamId(2L);
        project.setGithubRepo("owner/repo");
        when(projects.findById(1L)).thenReturn(Optional.of(project));
        when(teams.findByTeamIdAndLoginIgnoreCase(2L, "Alice")).thenReturn(Optional.of(new TeamMember()));
        var service = new ProjectInvitationMembershipService(projects, members, teams, activity);

        service.add(1L, 2L, "owner/repo", "Alice", "avatar", "admin");
        verify(members).save(argThat(member -> member.getProjectId().equals(1L) && member.getLogin().equals("Alice")));
        when(members.findByProjectIdAndLoginIgnoreCase(1L, "Alice")).thenReturn(Optional.of(new ProjectMember()));
        service.add(1L, 2L, "owner/repo", "Alice", "avatar", "admin");
        verify(members, times(1)).save(any());
        project.setTeamId(3L);
        assertThrows(ResponseStatusException.class,
                () -> service.add(1L, 2L, "owner/repo", "Alice", "avatar", "admin"));
    }
}
