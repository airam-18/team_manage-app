package com.example.demo.controller;

import com.example.demo.model.Project;
import com.example.demo.model.ProjectMember;
import com.example.demo.model.Role;
import com.example.demo.model.Task;
import com.example.demo.model.User;
import com.example.demo.repository.ActivityEventRepository;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.ReviewRecordRepository;
import com.example.demo.repository.TaskRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.ActivityService;
import com.example.demo.service.ProjectAccessService;
import com.example.demo.service.ProjectTeamService;
import com.example.demo.service.TaskManagementService;
import com.example.demo.service.TaskNotificationService;
import com.example.demo.service.TeamAccessService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectMemberControllerTest {
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final ProjectMemberRepository members = mock(ProjectMemberRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ProjectAccessService access = mock(ProjectAccessService.class);
    private final ProjectTeamService teams = mock(ProjectTeamService.class);
    private final ActivityService activity = mock(ActivityService.class);
    private final OAuth2User principal = mock(OAuth2User.class);
    private final User actor = new User();
    private final Project project = new Project();
    private final ProjectController controller = new ProjectController(projects, members,
            mock(ActivityEventRepository.class), mock(ReviewRecordRepository.class), activity, access, teams, users,
            mock(TeamAccessService.class));

    @BeforeEach
    void setUp() {
        actor.setRole(Role.ADMIN);
        actor.setLogin("admin");
        project.setId(1L);
        project.setTeamId(3L);
        when(access.current(principal)).thenReturn(actor);
        when(access.requireVisible(1L, actor)).thenReturn(project);
    }

    @Test
    void addsRegisteredUserAsMemberAndMakesThemAssignable() throws Exception {
        User user = new User();
        user.setLogin("alice");
        user.setAvatarUrl("https://example.test/avatar");
        user.setRole(Role.ADMIN);
        when(users.findById(2L)).thenReturn(Optional.of(user));
        when(members.save(any(ProjectMember.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ProjectMember member = controller.addMember(principal, 1L, new ProjectController.AddMember(2L));
        assertEquals("alice", member.getLogin());
        assertEquals(Role.DEVELOPER, member.getProjectRole());
        assertEquals(1L, member.getProjectId());
        verify(teams).syncMembers(project);
        verify(activity).record(1L, null, "admin", "MEMBER_ADDED", "Added alice to the project");

        TaskRepository tasks = mock(TaskRepository.class);
        when(projects.existsById(1L)).thenReturn(true);
        when(members.findByProjectIdAndLoginIgnoreCase(1L, "alice")).thenReturn(Optional.of(member));
        when(tasks.save(any(Task.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var task = new TaskManagementService(projects, members, tasks, activity, mock(TaskNotificationService.class)).create(1L, "Work", "alice", null, "admin");
        assertEquals("alice", task.assigneeLogin());
    }

    @Test
    void deniesNonAdminsAndRejectsUnknownOrExistingUsers() {
        actor.setRole(Role.DEVELOPER);
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> controller.addMember(principal, 1L, new ProjectController.AddMember(2L))).getStatusCode());
        verifyNoInteractions(users, members, teams);
        actor.setRole(Role.ADMIN);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> controller.addMember(principal, 1L, new ProjectController.AddMember(2L))).getStatusCode());
        User user = new User();
        user.setLogin("alice");
        when(users.findById(2L)).thenReturn(Optional.of(user));
        when(members.findByProjectIdAndLoginIgnoreCase(1L, "alice")).thenReturn(Optional.of(new ProjectMember()));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> controller.addMember(principal, 1L, new ProjectController.AddMember(2L))).getStatusCode());
        verify(members, never()).save(any());
        verifyNoInteractions(teams);
    }
}
