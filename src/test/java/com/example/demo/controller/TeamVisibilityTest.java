package com.example.demo.controller;

import com.example.demo.model.Project;
import com.example.demo.model.ProjectMember;
import com.example.demo.model.Role;
import com.example.demo.model.Team;
import com.example.demo.model.TeamMember;
import com.example.demo.model.User;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TeamMemberRepository;
import com.example.demo.repository.TeamRepository;
import com.example.demo.service.ProjectAccessService;
import com.example.demo.service.TeamAccessService;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TeamVisibilityTest {
    private final TeamRepository teams = mock(TeamRepository.class);
    private final TeamMemberRepository teamMembers = mock(TeamMemberRepository.class);
    private final ProjectMemberRepository projectMembers = mock(ProjectMemberRepository.class);
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final ProjectAccessService access = mock(ProjectAccessService.class);
    private final TeamAccessService teamAccess = new TeamAccessService(teamMembers, projectMembers, projects);
    private final TeamController controller = new TeamController(teams, teamMembers, projects, access, teamAccess);
    private final OAuth2User principal = mock(OAuth2User.class);

    @Test
    void showsOnlyOwnAndLinkedProjectTeamsAndRejectsOtherTeamEdits() {
        User user = new User();
        user.setRole(Role.TEAM_LEAD);
        user.setLogin("Alice");
        when(access.current(principal)).thenReturn(user);
        TeamMember membership = new TeamMember();
        membership.setTeamId(1L);
        when(teamMembers.findByLoginIgnoreCase("Alice")).thenReturn(List.of(membership));
        ProjectMember projectMember = new ProjectMember();
        projectMember.setProjectId(10L);
        when(projectMembers.findByLoginIgnoreCase("Alice")).thenReturn(List.of(projectMember));
        Project project = new Project();
        project.setTeamId(2L);
        when(projects.findAllById(List.of(10L))).thenReturn(List.of(project));
        Team own = new Team();
        own.setId(1L);
        Team linked = new Team();
        linked.setId(2L);
        when(teams.findAllById(Set.of(1L, 2L))).thenReturn(List.of(own, linked));

        assertEquals(List.of(1L, 2L), controller.list(principal).stream().map(TeamController.TeamView::id).toList());
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> controller.addMember(principal, 3L, new TeamController.MemberRequest("outsider"))).getStatusCode());
        verify(teams, never()).findById(3L);
    }

    @Test
    void adminsSeeAllTeamsAndNewLeadsJoinTeamsTheyCreate() {
        User user = new User();
        user.setRole(Role.ADMIN);
        user.setLogin("admin");
        when(access.current(principal)).thenReturn(user);
        Team team = new Team();
        team.setId(1L);
        when(teams.findAll()).thenReturn(List.of(team));
        assertEquals(1, controller.list(principal).size());

        user.setRole(Role.TEAM_LEAD);
        when(teams.save(any(Team.class))).thenAnswer(invocation -> {
            Team created = invocation.getArgument(0);
            created.setId(2L);
            return created;
        });
        when(teams.findById(2L)).thenAnswer(invocation -> {
            Team created = new Team();
            created.setId(2L);
            return java.util.Optional.of(created);
        });
        controller.create(principal, new TeamController.TeamRequest("New", null, null));
        verify(teamMembers).save(argThat(member -> member.getTeamId().equals(2L) && member.getLogin().equals("admin")));
    }
}
