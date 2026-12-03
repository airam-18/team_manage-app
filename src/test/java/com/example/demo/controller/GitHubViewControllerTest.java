package com.example.demo.controller;

import com.example.demo.model.Project;
import com.example.demo.model.ProjectMember;
import com.example.demo.model.Role;
import com.example.demo.model.Task;
import com.example.demo.model.User;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
import com.example.demo.service.ProjectAccessService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.user.OAuth2User;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class GitHubViewControllerTest {
    @Test
    void overviewOnlyIncludesMembersProjectsAndTasks() {
        ProjectRepository projects = mock(ProjectRepository.class);
        TaskRepository tasks = mock(TaskRepository.class);
        ProjectMemberRepository members = mock(ProjectMemberRepository.class);
        ProjectAccessService access = mock(ProjectAccessService.class);
        OAuth2User principal = mock(OAuth2User.class);
        User user = new User();
        user.setRole(Role.DEVELOPER);
        user.setLogin("alice");
        ProjectMember member = new ProjectMember();
        member.setProjectId(1L);
        Project project = new Project();
        project.setId(1L);
        Task task = new Task();
        task.setId(3L);
        when(access.current(principal)).thenReturn(user);
        when(members.findByLoginIgnoreCase("alice")).thenReturn(List.of(member));
        when(projects.findAllById(List.of(1L))).thenReturn(List.of(project));
        when(tasks.findByProjectId(1L)).thenReturn(List.of(task));

        var overview = new GitHubViewController(projects, tasks, members, access).overview(principal);
        assertEquals(1, overview.projects().size());
        assertEquals(3L, overview.tasks().get(0).id());
        verify(projects, never()).findAll();
        verify(tasks, never()).findAll();
    }
}
