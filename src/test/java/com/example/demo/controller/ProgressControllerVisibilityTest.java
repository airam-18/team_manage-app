package com.example.demo.controller;

import com.example.demo.model.ProjectMember;
import com.example.demo.model.Role;
import com.example.demo.model.Task;
import com.example.demo.model.User;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.TaskRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.ProjectAccessService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.user.OAuth2User;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProgressControllerVisibilityTest {
    @Test
    void myWorkDoesNotExposeTasksFromProjectsWithoutMembership() {
        TaskRepository tasks = mock(TaskRepository.class);
        ProjectMemberRepository members = mock(ProjectMemberRepository.class);
        UserRepository users = mock(UserRepository.class);
        OAuth2User principal = mock(OAuth2User.class);
        User user = new User();
        user.setLogin("Alice");
        user.setRole(Role.DEVELOPER);
        when(principal.getAttribute("appUserId")).thenReturn(1L);
        when(users.findById(1L)).thenReturn(Optional.of(user));
        ProjectMember membership = new ProjectMember();
        membership.setProjectId(10L);
        when(members.findByLoginIgnoreCase("Alice")).thenReturn(List.of(membership));
        Task allowed = new Task();
        allowed.setId(1L);
        allowed.setProjectId(10L);
        allowed.setAssigneeLogin("alice");
        allowed.setStatus("TODO");
        Task excluded = new Task();
        excluded.setId(2L);
        excluded.setProjectId(20L);
        excluded.setAssigneeLogin("Alice");
        excluded.setReviewer("Alice");
        excluded.setStatus("IN_REVIEW");
        when(tasks.findAll()).thenReturn(List.of(allowed, excluded));
        ProgressController controller = new ProgressController(tasks, members, users, mock(ProjectAccessService.class));
        assertEquals(List.of(1L), controller.myTasks(principal).assigned().stream().map(ProgressController.TaskItem::id).toList());
        assertTrue(controller.myTasks(principal).reviewsRequested().isEmpty());
        user.setRole(Role.ADMIN);
        assertEquals(2, controller.myTasks(principal).assigned().size());
    }
}
