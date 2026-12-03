package com.example.demo.controller;

import com.example.demo.model.Project;
import com.example.demo.model.Team;
import com.example.demo.model.User;
import com.example.demo.repository.ActivityEventRepository;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.ReviewRecordRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.ActivityService;
import com.example.demo.service.ProjectAccessService;
import com.example.demo.service.ProjectTeamService;
import com.example.demo.service.TeamAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectTeamControllerTest {
    @Test
    void attachesOrCreatesTeamAndSynchronizesExistingProjectMembers() {
        ProjectRepository projects = mock(ProjectRepository.class);
        ProjectTeamService teams = mock(ProjectTeamService.class);
        ProjectAccessService access = mock(ProjectAccessService.class);
        TeamAccessService teamAccess = mock(TeamAccessService.class);
        OAuth2User principal = mock(OAuth2User.class);
        User user = new User();
        user.setLogin("owner");
        Project project = new Project();
        project.setId(1L);
        project.setOwnerLogin("owner");
        Team team = new Team();
        team.setId(4L);
        when(access.current(principal)).thenReturn(user);
        when(access.requireVisible(1L, user)).thenReturn(project);
        when(projects.save(project)).thenReturn(project);
        when(teams.createTeam("Example", "owner")).thenReturn(team);
        ProjectController controller = new ProjectController(projects, mock(ProjectMemberRepository.class),
                mock(ActivityEventRepository.class), mock(ReviewRecordRepository.class),
                mock(ActivityService.class), access, teams, mock(UserRepository.class), teamAccess);

        assertEquals(4L, controller.createTeam(principal, 1L, new ProjectController.CreateProjectTeam("Example")).getTeamId());
        verify(teams).syncMembers(project);
        assertThrows(ResponseStatusException.class,
                () -> controller.createTeam(principal, 1L, new ProjectController.CreateProjectTeam("Another")));
        controller.assignTeam(principal, 1L, new ProjectController.TeamAssignment(5L));
        verify(teamAccess).requireVisible(5L, user);
        verify(teams).requireTeam(5L);
        verify(teams, times(2)).syncMembers(project);
        assertEquals(5L, project.getTeamId());
    }
}
