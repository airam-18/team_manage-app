package com.example.demo.service;

import com.example.demo.model.Project;
import com.example.demo.model.Task;
import com.example.demo.model.User;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GitHubImportTasksTest {
    @Test
    void importsIssuesAndPullRequestsForTaskListAndUpdatesExistingItems() throws Exception {
        ProjectRepository projects = mock(ProjectRepository.class);
        ProjectMemberRepository members = mock(ProjectMemberRepository.class);
        TaskRepository tasks = mock(TaskRepository.class);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        Project project = new Project();
        project.setId(1L);
        project.setGithubRepo("owner/repo");
        when(projects.findById(1L)).thenReturn(Optional.of(project));
        when(projects.existsById(1L)).thenReturn(true);
        Map<String, Task> stored = new HashMap<>();
        when(tasks.findByProjectIdAndKindAndGithubNumber(eq(1L), anyString(), anyInt()))
                .thenAnswer(invocation -> Optional.ofNullable(stored.get(invocation.getArgument(1) + ":" + invocation.getArgument(2))));
        when(tasks.save(any(Task.class))).thenAnswer(invocation -> {
            Task task = invocation.getArgument(0);
            stored.put(task.getKind() + ":" + task.getGithubNumber(), task);
            return task;
        });
        when(tasks.findByProjectId(1L)).thenAnswer(invocation -> new ArrayList<>(stored.values()));
        for (int i = 0; i < 2; i++) {
            server.expect(requestTo("https://api.github.com/repos/owner/repo/collaborators?per_page=100&page=1"))
                    .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
            server.expect(requestTo("https://api.github.com/repos/owner/repo/issues?state=all&per_page=100&page=1"))
                    .andRespond(withSuccess("""
                            [{"number":1,"title":"Fix login","state":"open",
                              "html_url":"https://github.com/owner/repo/issues/1","assignee":{"login":"alexia"}},
                             {"number":2,"pull_request":{},"title":"PR placeholder"}]
                            """, MediaType.APPLICATION_JSON));
            server.expect(requestTo("https://api.github.com/repos/owner/repo/pulls?state=all&per_page=100&page=1"))
                    .andRespond(withSuccess("""
                            [{"number":2,"title":"Implement feature","state":"open",
                              "html_url":"https://github.com/owner/repo/pull/2","user":{"login":"alexia"},
                              "requested_reviewers":[]}]
                            """, MediaType.APPLICATION_JSON));
        }
        User user = new User();
        user.setGithubToken("test-token");
        GitHubImportService importer = new GitHubImportService(projects, tasks, members,
                mock(ActivityService.class), mock(ProjectTeamService.class), mock(TaskNotificationService.class), builder);
        assertEquals(1, importer.importProject(1L, user, "owner/repo", List.of()).issues());
        assertEquals(1, importer.importProject(1L, user, "owner/repo", List.of()).pullRequests());
        assertEquals(2, stored.size());
        TaskManagementService taskService = new TaskManagementService(projects, members, tasks, mock(ActivityService.class), mock(TaskNotificationService.class));
        var result = taskService.list(1L);
        assertEquals(2, result.size());
        assertTrue(result.stream().anyMatch(task -> "ISSUE".equals(task.kind())
                && "Fix login".equals(task.title()) && "alexia".equals(task.assigneeLogin())));
        assertTrue(result.stream().anyMatch(task -> "PULL_REQUEST".equals(task.kind())
                && "Implement feature".equals(task.title()) && "alexia".equals(task.assigneeLogin())));
        server.verify();
    }
}
