package com.example.demo.rmi;

import com.example.demo.model.Project;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
import com.example.demo.service.TaskManagementService;
import java.net.ServerSocket;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.Optional;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RmiConnectionTest {
    @Test
    void registryReturnsWorkingServiceStubOnLoopback() throws Exception {
        ProjectRepository projects = mock(ProjectRepository.class);
        TaskRepository tasks = mock(TaskRepository.class);
        Project project = new Project();
        project.setId(7L);
        when(projects.findById(7L)).thenReturn(Optional.of(project));

        int registryPort;
        try (ServerSocket socket = new LoopbackSocketFactory().createServerSocket(0)) {
            assertTrue(socket.getInetAddress().isLoopbackAddress());
            registryPort = socket.getLocalPort();
        }
        TaskManagementService taskManagement = mock(TaskManagementService.class);
        GitHubServiceImpl implementation = new GitHubServiceImpl(projects, tasks, taskManagement, 0);
        Registry registry = null;
        try {
            registry = LocateRegistry.createRegistry(registryPort, null, new LoopbackSocketFactory());
            registry.rebind(GitHubService.BIND_NAME, implementation);
            GitHubService client = (GitHubService) LocateRegistry.getRegistry("127.0.0.1", registryPort)
                    .lookup(GitHubService.BIND_NAME);
            assertEquals("Team Management RMI service is available", client.ping());
            TaskData task = new TaskData(5, 7L, "Task", "TODO", "TASK", null, null, null, null, null, false, "MEDIUM");
            when(taskManagement.list(7)).thenReturn(List.of(task));
            assertEquals(List.of(task), client.listTasks(7));
            when(taskManagement.updateStatus(7, 5, "BAD", "alice"))
                    .thenThrow(new TaskOperationException(TaskOperationException.Reason.INVALID, "Invalid task status"));
            assertEquals(TaskOperationException.Reason.INVALID,
                    assertThrows(TaskOperationException.class, () -> client.updateTaskStatus(7, 5, "BAD", "alice")).getReason());
            client.connectRepository(7L, "owner/repository", null);
            assertEquals("owner/repository", project.getGithubRepo());
            verify(projects).save(project);
        } finally {
            if (registry != null) UnicastRemoteObject.unexportObject(registry, true);
            UnicastRemoteObject.unexportObject(implementation, true);
        }
    }
}
