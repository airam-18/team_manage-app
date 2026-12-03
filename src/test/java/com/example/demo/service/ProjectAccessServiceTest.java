package com.example.demo.service;

import com.example.demo.model.Project;
import com.example.demo.model.ProjectMember;
import com.example.demo.model.Role;
import com.example.demo.model.User;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectAccessServiceTest {
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final ProjectMemberRepository members = mock(ProjectMemberRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ProjectAccessService access = new ProjectAccessService(projects, members, users);

    @Test
    void allowsAdminAndProjectMember() {
        Project project = new Project();
        when(projects.findById(1L)).thenReturn(Optional.of(project));
        User user = new User();
        user.setRole(Role.ADMIN);
        assertSame(project, access.requireVisible(1L, user));

        user.setRole(Role.TEAM_LEAD);
        user.setLogin("member");
        when(members.findByProjectIdAndLoginIgnoreCase(1L, "member")).thenReturn(Optional.of(new ProjectMember()));
        assertSame(project, access.requireVisible(1L, user));
    }

    @Test
    void rejectsNonMemberAndMissingProject() {
        User user = new User();
        user.setRole(Role.TEAM_LEAD);
        user.setLogin("outsider");
        when(projects.findById(1L)).thenReturn(Optional.of(new Project()));

        ResponseStatusException forbidden = assertThrows(ResponseStatusException.class,
                () -> access.requireVisible(1L, user));
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatusCode());
        ResponseStatusException missing = assertThrows(ResponseStatusException.class,
                () -> access.requireVisible(2L, user));
        assertEquals(HttpStatus.NOT_FOUND, missing.getStatusCode());
    }
}
