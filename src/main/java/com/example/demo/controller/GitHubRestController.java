package com.example.demo.controller;

import com.example.demo.model.Task;
import com.example.demo.model.User;
import com.example.demo.repository.TaskRepository;
import com.example.demo.rmi.GitHubService;
import com.example.demo.rmi.TaskData;
import com.example.demo.rmi.TaskOperationException;
import com.example.demo.service.ProjectAccessService;
import com.example.demo.service.TaskNotificationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** REST facade for GitHub and project-task RMI operations. */
@RestController
@RequestMapping("/api")
public class GitHubRestController {

    public record ConnectRequest(String repoFullName, String webhookSecret) {}
    public record PullRequestRequest(String pullRequestUrl) {}
    public record ReviewRequest(String reviewer) {}
    public record StatusRequest(String status) {}
    public record TaskCreateRequest(String title, String assigneeLogin, LocalDate deadline, String priority) {}

    private final int rmiPort;
    private final TaskRepository tasks;
    private final ProjectAccessService access;
    private final TaskNotificationService notifications;

    public GitHubRestController(@Value("${rmi.port:1099}") int rmiPort, TaskRepository tasks, ProjectAccessService access,
                                TaskNotificationService notifications) {
        this.rmiPort = rmiPort;
        this.tasks = tasks;
        this.access = access;
        this.notifications = notifications;
    }

    @PostMapping("/tasks")
    @Transactional
    public Task createTask(@RequestBody Task task, @AuthenticationPrincipal OAuth2User principal) {
        if (task.getProjectId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "projectId required");
        }
        access.requireVisible(task.getProjectId(), access.current(principal));
        task.setId(0);
        task = tasks.save(task);
        notifications.assignmentChanged(task, null);
        return task;
    }

    @GetMapping("/projects/{id}/tasks")
    public List<TaskData> projectTasks(@PathVariable long id, @AuthenticationPrincipal OAuth2User principal) {
        access.requireVisible(id, access.current(principal));
        return taskCall(service -> service.listTasks(id));
    }

    @PostMapping("/projects/{id}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskData createProjectTask(@PathVariable long id, @RequestBody TaskCreateRequest req,
                                      @AuthenticationPrincipal OAuth2User principal) {
        User user = access.current(principal);
        access.requireVisible(id, user);
        return taskCall(service -> service.createTaskWithPriority(id, req.title(), req.assigneeLogin(), req.deadline(), req.priority(), user.getLogin()));
    }

    @PostMapping("/projects/{projectId}/tasks/{taskId}/status")
    public TaskData updateProjectTaskStatus(@PathVariable long projectId, @PathVariable long taskId,
                                            @RequestBody StatusRequest req,
                                            @AuthenticationPrincipal OAuth2User principal) {
        User user = access.current(principal);
        access.requireVisible(projectId, user);
        return taskCall(service -> service.updateTaskStatus(projectId, taskId, req.status(), user.getLogin()));
    }

    @PutMapping("/projects/{projectId}/tasks/{taskId}")
    public TaskData editProjectTask(@PathVariable long projectId, @PathVariable long taskId,
                                    @RequestBody TaskCreateRequest req,
                                    @AuthenticationPrincipal OAuth2User principal) {
        User user = access.current(principal);
        access.requireVisible(projectId, user);
        return taskCall(service -> service.editTaskWithPriority(projectId, taskId, req.title(), req.assigneeLogin(),
                req.deadline(), req.priority(), user.getLogin()));
    }

    @PostMapping("/projects/{id}/github/connect")
    public Map<String, String> connect(@PathVariable long id, @RequestBody ConnectRequest req,
                                       @AuthenticationPrincipal OAuth2User principal) {
        access.requireVisible(id, access.current(principal));
        call(s -> s.connectRepository(id, req.repoFullName(), req.webhookSecret()));
        return Map.of("status", "connected");
    }

    @PostMapping("/tasks/{id}/pull-request")
    public Map<String, String> linkPr(@PathVariable long id, @RequestBody PullRequestRequest req,
                                      @AuthenticationPrincipal OAuth2User principal) {
        requireTaskVisible(id, principal);
        String url = req.pullRequestUrl();
        if (url == null || !url.matches("(?i)https?://.+")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "pullRequestUrl must be http(s)");
        }
        call(s -> s.linkPullRequest(id, url));
        return Map.of("status", "linked");
    }

    @PostMapping("/tasks/{id}/review")
    public Map<String, String> requestReview(@PathVariable long id, @RequestBody ReviewRequest req,
                                             @AuthenticationPrincipal OAuth2User principal) {
        requireTaskVisible(id, principal);
        call(s -> s.requestCodeReview(id, req.reviewer()));
        return Map.of("status", "requested");
    }

    @PostMapping("/tasks/{id}/status")
    public Map<String, String> updateStatus(@PathVariable long id, @RequestBody StatusRequest req,
                                            @AuthenticationPrincipal OAuth2User principal) {
        Task task = requireTaskVisible(id, principal);
        if (req.status() == null || req.status().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "status required");
        }
        if (!"TASK".equals(task.getKind())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "GitHub items must be updated on GitHub");
        }
        TaskData updated = updateProjectTaskStatus(task.getProjectId(), id, req, principal);
        return Map.of("status", updated.status());
    }

    private Task requireTaskVisible(long id, OAuth2User principal) {
        Task task = tasks.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found"));
        if (task.getProjectId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Task has no project");
        }
        access.requireVisible(task.getProjectId(), access.current(principal));
        return task;
    }

    private interface RmiCall { void run(GitHubService s) throws RemoteException; }
    private interface RmiTaskCall<T> { T run(GitHubService s) throws RemoteException, TaskOperationException; }

    private <T> T taskCall(RmiTaskCall<T> action) {
        try {
            GitHubService service = (GitHubService) LocateRegistry.getRegistry("127.0.0.1", rmiPort)
                    .lookup(GitHubService.BIND_NAME);
            return action.run(service);
        } catch (TaskOperationException e) {
            HttpStatus status = e.getReason() == TaskOperationException.Reason.NOT_FOUND
                    ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
            throw new ResponseStatusException(status, e.getMessage(), e);
        } catch (java.rmi.NotBoundException | RemoteException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "RMI task service unavailable", e);
        }
    }

    private void call(RmiCall c) {
        try {
            GitHubService s = (GitHubService) LocateRegistry.getRegistry("localhost", rmiPort)
                    .lookup(GitHubService.BIND_NAME);
            c.run(s);
        } catch (RemoteException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, rootMessage(e));
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "RMI service unavailable");
        }
    }

    private static String rootMessage(Throwable t) {
        while (t.getCause() != null) t = t.getCause();
        return t.getMessage();
    }
}
