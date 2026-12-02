package com.example.demo.controller;

import com.example.demo.model.Project;
import com.example.demo.model.Task;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
import com.example.demo.rmi.GitHubServiceImpl;
import com.example.demo.service.ActivityService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GitHubWebhookSecurityTest {
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final ActivityService activity = mock(ActivityService.class);
    private final GitHubServiceImpl github = mock(GitHubServiceImpl.class);
    private final GitHubWebhookController controller =
            new GitHubWebhookController(projects, tasks, activity, github, new ObjectMapper());

    @BeforeEach
    void setUp() throws Exception {
        Project project = new Project();
        project.setId(1L);
        project.setGithubRepo("owner/repo");
        when(projects.findByGithubRepo("owner/repo")).thenReturn(Optional.of(project));
        when(github.verifySignature(eq(1L), anyString(), eq("valid"))).thenReturn(true);
    }

    @Test
    void rejectsAnotherRepositorysPullRequestForBothEventTypes() throws Exception {
        String payload = """
                {"repository":{"full_name":"owner/repo"},"action":"submitted",
                 "pull_request":{"number":4,"html_url":"https://github.com/other/repo/pull/4"}}
                """;
        assertEquals(HttpStatus.BAD_REQUEST, controller.receive("pull_request", "valid", payload).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, controller.receive("pull_request_review", "valid", payload).getStatusCode());
        verifyNoInteractions(tasks, activity);
        verify(github, never()).updateStatusByPullRequest(anyLong(), anyString(), anyString());
    }

    @Test
    void scopesStatusAndReviewUpdatesToVerifiedProject() throws Exception {
        String url = "https://github.com/owner/repo/pull/4";
        Task task = new Task();
        task.setId(7);
        task.setProjectId(1L);
        task.setTitle("Fix");
        when(tasks.findByProjectIdAndPullRequestUrl(1L, url)).thenReturn(List.of(task));
        when(github.updateStatusByPullRequest(1L, url, "DONE")).thenReturn(1);
        String pull = """
                {"repository":{"full_name":"owner/repo"},"action":"closed",
                 "pull_request":{"number":4,"html_url":"https://github.com/owner/repo/pull/4","merged":true}}
                """;
        assertEquals(HttpStatus.OK, controller.receive("pull_request", "valid", pull).getStatusCode());
        verify(github).updateStatusByPullRequest(1L, url, "DONE");
        String review = """
                {"repository":{"full_name":"owner/repo"},"action":"submitted",
                 "pull_request":{"number":4,"html_url":"https://github.com/owner/repo/pull/4"},
                 "review":{"state":"approved","user":{"login":"alice"}}}
                """;
        assertEquals(HttpStatus.OK, controller.receive("pull_request_review", "valid", review).getStatusCode());
        assertEquals("APPROVED", task.getReviewState());
        verify(tasks, times(2)).findByProjectIdAndPullRequestUrl(1L, url);
        verify(tasks).save(task);
    }

    @Test
    void rejectsInvalidSignatureBeforeUpdating() throws Exception {
        String payload = "{\"repository\":{\"full_name\":\"owner/repo\"}}";
        assertEquals(HttpStatus.UNAUTHORIZED, controller.receive("pull_request", "bad", payload).getStatusCode());
        verifyNoInteractions(tasks, activity);
    }
}
