package com.example.demo.controller;

import com.example.demo.model.Task;
import com.example.demo.model.User;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
import com.example.demo.rmi.GitHubService;
import com.example.demo.rmi.GitHubServiceImpl;
import com.example.demo.rmi.LoopbackSocketFactory;
import com.example.demo.rmi.TaskData;
import com.example.demo.service.ActivityService;
import com.example.demo.service.ProjectAccessService;
import com.example.demo.service.TaskManagementService;
import com.example.demo.service.TaskNotificationService;
import java.net.ServerSocket;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.time.LocalDate;
import java.util.Optional;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TaskRmiControllerTest {
    @Test
    void rejectsLegacyStatusChangesForImportedItems() {
        TaskRepository tasks = mock(TaskRepository.class);
        ProjectAccessService access = mock(ProjectAccessService.class);
        OAuth2User principal = mock(OAuth2User.class);
        Task imported = new Task();
        imported.setId(42);
        imported.setProjectId(3L);
        imported.setKind("PULL_REQUEST");
        when(tasks.findById(42L)).thenReturn(Optional.of(imported));
        GitHubRestController controller = new GitHubRestController(0, tasks, access, mock(TaskNotificationService.class));
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> controller.updateStatus(42, new GitHubRestController.StatusRequest("DONE"), principal));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(tasks, never()).save(any());
    }

    @Test
    void createsAndUpdatesThroughRmiAndDeniesNonMembers() throws Exception {
        ProjectRepository projects = mock(ProjectRepository.class);
        ProjectMemberRepository members = mock(ProjectMemberRepository.class);
        TaskRepository tasks = mock(TaskRepository.class);
        ActivityService activity = mock(ActivityService.class);
        ProjectAccessService access = mock(ProjectAccessService.class);
        OAuth2User principal = mock(OAuth2User.class);
        User user = new User();
        user.setLogin("alice");
        when(access.current(principal)).thenReturn(user);
        when(projects.existsById(3L)).thenReturn(true);
        Task[] saved = new Task[1];
        when(tasks.save(any(Task.class))).thenAnswer(invocation -> {
            saved[0] = invocation.getArgument(0);
            saved[0].setId(42L);
            return saved[0];
        });
        when(tasks.findById(42L)).thenAnswer(invocation -> Optional.ofNullable(saved[0]));
        when(tasks.findByProjectId(3L)).thenAnswer(invocation -> saved[0] == null ? List.of() : List.of(saved[0]));
        TaskManagementService service = new TaskManagementService(projects, members, tasks, activity, mock(TaskNotificationService.class));
        GitHubServiceImpl implementation = new GitHubServiceImpl(projects, tasks, service, 0);
        int port;
        try (ServerSocket socket = new LoopbackSocketFactory().createServerSocket(0)) {
            port = socket.getLocalPort();
        }
        Registry registry = null;
        try {
            registry = LocateRegistry.createRegistry(port, null, new LoopbackSocketFactory());
            registry.rebind(GitHubService.BIND_NAME, implementation);
            GitHubRestController controller = new GitHubRestController(port, tasks, access, mock(TaskNotificationService.class));
            var request = new GitHubRestController.TaskCreateRequest("Task", null, LocalDate.of(2030, 1, 1), "HIGH");
            TaskData created = controller.createProjectTask(3, request, principal);
            assertEquals(42, created.id());
            assertEquals("TODO", created.status());
            assertEquals("HIGH", created.priority());
            assertEquals("Task", controller.projectTasks(3, principal).get(0).title());
            assertEquals("HIGH", controller.projectTasks(3, principal).get(0).priority());
            TaskData edited = controller.editProjectTask(3, 42,
                    new GitHubRestController.TaskCreateRequest("Edited", null, null, null), principal);
            assertEquals("Edited", edited.title());
            assertEquals("HIGH", edited.priority());
            assertNull(edited.deadline());
            ResponseStatusException invalidPriority = assertThrows(ResponseStatusException.class,
                    () -> controller.editProjectTask(3, 42,
                            new GitHubRestController.TaskCreateRequest("Edited", null, null, "INVALID"), principal));
            assertEquals(HttpStatus.BAD_REQUEST, invalidPriority.getStatusCode());
            TaskData updated = controller.updateProjectTaskStatus(3, 42,
                    new GitHubRestController.StatusRequest("DONE"), principal);
            assertEquals("DONE", updated.status());
            ResponseStatusException invalid = assertThrows(ResponseStatusException.class,
                    () -> controller.updateProjectTaskStatus(3, 42,
                            new GitHubRestController.StatusRequest("BAD"), principal));
            assertEquals(HttpStatus.BAD_REQUEST, invalid.getStatusCode());

            when(access.requireVisible(3L, user)).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN));
            assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                    () -> controller.createProjectTask(3, request, principal)).getStatusCode());
            verify(tasks, times(3)).save(any(Task.class));
        } finally {
            if (registry != null) UnicastRemoteObject.unexportObject(registry, true);
            UnicastRemoteObject.unexportObject(implementation, true);
        }
    }
}
