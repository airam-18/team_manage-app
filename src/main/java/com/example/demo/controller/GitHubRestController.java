package com.example.demo.controller;

import com.example.demo.model.Task;
import com.example.demo.repository.TaskRepository;
import com.example.demo.rmi.GitHubService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.util.Map;

/** REST facade: every call goes through the RMI GitHubService. */
@RestController
@RequestMapping("/api")
public class GitHubRestController {

    public record ConnectRequest(String repoFullName, String webhookSecret) {}
    public record PullRequestRequest(String pullRequestUrl) {}
    public record ReviewRequest(String reviewer) {}
    public record StatusRequest(String status) {}

    private final int rmiPort;
    private final TaskRepository tasks;

    public GitHubRestController(@Value("${rmi.port:1099}") int rmiPort, TaskRepository tasks) {
        this.rmiPort = rmiPort;
        this.tasks = tasks;
    }

    @PostMapping("/tasks")
    public Task createTask(@RequestBody Task task) {
        task.setId(0);
        return tasks.save(task);
    }

    @PostMapping("/projects/{id}/github/connect")
    public Map<String, String> connect(@PathVariable long id, @RequestBody ConnectRequest req) {
        call(s -> s.connectRepository(id, req.repoFullName(), req.webhookSecret()));
        return Map.of("status", "connected");
    }

    @PostMapping("/tasks/{id}/pull-request")
    public Map<String, String> linkPr(@PathVariable long id, @RequestBody PullRequestRequest req) {
        String url = req.pullRequestUrl();
        if (url == null || !url.matches("(?i)https?://.+")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "pullRequestUrl must be http(s)");
        }
        call(s -> s.linkPullRequest(id, url));
        return Map.of("status", "linked");
    }

    @PostMapping("/tasks/{id}/review")
    public Map<String, String> requestReview(@PathVariable long id, @RequestBody ReviewRequest req) {
        call(s -> s.requestCodeReview(id, req.reviewer()));
        return Map.of("status", "requested");
    }

    @PostMapping("/tasks/{id}/status")
    public Map<String, String> updateStatus(@PathVariable long id, @RequestBody StatusRequest req) {
        call(s -> s.autoUpdateTaskStatus(id, req.status()));
        return Map.of("status", req.status());
    }

    private interface RmiCall { void run(GitHubService s) throws RemoteException; }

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
