package com.example.demo.rmi;

import com.example.demo.model.Project;
import com.example.demo.model.Task;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
import com.example.demo.service.TaskManagementService;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class GitHubWebhookRmiTest {
    @Test
    void scopesUpdatesToProjectAndRejectsCrossProjectRmiEvent() throws Exception {
        ProjectRepository projects = mock(ProjectRepository.class);
        TaskRepository tasks = mock(TaskRepository.class);
        GitHubServiceImpl service = new GitHubServiceImpl(projects, tasks, mock(TaskManagementService.class), 0);
        try {
            Task own = new Task();
            own.setProjectId(1L);
            when(tasks.findByProjectIdAndPullRequestUrl(1L, "url")).thenReturn(List.of(own));
            assertEquals(1, service.updateStatusByPullRequest(1L, "url", "DONE"));
            assertEquals("DONE", own.getStatus());
            verify(tasks).saveAll(List.of(own));

            Project project = new Project();
            project.setWebhookSecret("secret");
            when(projects.findById(1L)).thenReturn(Optional.of(project));
            Task other = new Task();
            other.setProjectId(2L);
            when(tasks.findById(9L)).thenReturn(Optional.of(other));
            String payload = "{}";
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec("secret".getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"));
            String signature = "sha256=" + java.util.HexFormat.of().formatHex(mac.doFinal(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            assertThrows(RemoteException.class,
                    () -> service.receiveWebhookEvent(1L, "pull_request_merged", payload, signature, 9L));
            verify(tasks, never()).save(any(Task.class));
        } finally {
            UnicastRemoteObject.unexportObject(service, true);
        }
    }
}
