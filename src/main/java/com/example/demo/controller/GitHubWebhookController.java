package com.example.demo.controller;

import com.example.demo.model.Project;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
import com.example.demo.service.ActivityService;
import com.example.demo.rmi.GitHubServiceImpl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.rmi.RemoteException;
import java.util.Map;

/** Receives GitHub webhooks; the raw body is verified with the project's secret before anything is processed. */
@RestController
@RequestMapping("/api/webhooks")
public class GitHubWebhookController {

    private final ProjectRepository projects;
    private final TaskRepository tasks;
    private final ActivityService activity;
    private final GitHubServiceImpl github;
    private final ObjectMapper mapper;

    public GitHubWebhookController(ProjectRepository projects, TaskRepository tasks, ActivityService activity, GitHubServiceImpl github, ObjectMapper mapper) {
        this.projects = projects;
        this.tasks = tasks;
        this.activity = activity;
        this.github = github;
        this.mapper = mapper;
    }

    @PostMapping("/github")
    public ResponseEntity<Map<String, String>> receive(
            @RequestHeader(value = "X-GitHub-Event", required = false) String event,
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
            @RequestBody String payload) throws RemoteException {

        JsonNode json;
        try {
            json = mapper.readTree(payload);
        } catch (Exception e) {
            return respond(HttpStatus.BAD_REQUEST, "invalid payload");
        }

        // Unknown repo and bad signature get the same answer so repos can't be probed.
        String repo = json.path("repository").path("full_name").asString("");
        Project project = projects.findByGithubRepo(repo).orElse(null);
        if (project == null || !github.verifySignature(project.getId(), payload, signature)) {
            return respond(HttpStatus.UNAUTHORIZED, "invalid signature");
        }

        if ("ping".equals(event)) {
            return respond(HttpStatus.OK, "pong");
        }
        if (("pull_request".equals(event) || "pull_request_review".equals(event))
                && !belongsToRepository(json, project)) {
            return respond(HttpStatus.BAD_REQUEST, "pull request does not match repository");
        }
        if ("pull_request_review".equals(event)) {
            return handleReview(json, project);
        }
        if (!"pull_request".equals(event)) {
            return respond(HttpStatus.ACCEPTED, "ignored event");
        }

        String url = json.path("pull_request").path("html_url").asString("");
        String action = json.path("action").asString("");
        boolean merged = json.path("pull_request").path("merged").asBoolean(false);

        String status = switch (action) {
            case "opened", "reopened", "ready_for_review" -> "IN_REVIEW";
            case "closed" -> merged ? "DONE" : "IN_PROGRESS";
            default -> null;
        };
        if (status == null) {
            return respond(HttpStatus.ACCEPTED, "ignored action");
        }

        int updated = github.updateStatusByPullRequest(project.getId(), url, status);
        String actor = json.path("sender").path("login").asString("github");
        tasks.findByProjectIdAndPullRequestUrl(project.getId(), url).forEach(t -> activity.record(project.getId(), t.getId(), actor,
                "PR_" + action.toUpperCase(), t.getTitle() + " -> " + status));
        return respond(HttpStatus.OK, updated == 0 ? "no linked task" : "status " + status);
    }

    private ResponseEntity<Map<String, String>> handleReview(JsonNode json, Project project) {
        if (!"submitted".equals(json.path("action").asString(""))) {
            return respond(HttpStatus.ACCEPTED, "ignored action");
        }
        String state = switch (json.path("review").path("state").asString("").toLowerCase()) {
            case "approved" -> "APPROVED";
            case "changes_requested" -> "CHANGES_REQUESTED";
            case "commented" -> "COMMENTED";
            default -> null;
        };
        if (state == null) {
            return respond(HttpStatus.ACCEPTED, "ignored review state");
        }
        var linked = tasks.findByProjectIdAndPullRequestUrl(project.getId(),
                json.path("pull_request").path("html_url").asString(""));
        linked.forEach(t -> {
            ReviewController.applyState(t, state);
            tasks.save(t);
            activity.record(project.getId(), t.getId(), json.path("review").path("user").path("login").asString("github"),
                    "REVIEW_DECIDED", state + " on " + t.getTitle());
        });
        return respond(HttpStatus.OK, linked.isEmpty() ? "no linked task" : "review " + state);
    }

    private boolean belongsToRepository(JsonNode json, Project project) {
        JsonNode pullRequest = json.path("pull_request");
        int number = pullRequest.path("number").asInt(0);
        if (number <= 0 || project.getGithubRepo() == null) return false;
        String expected = "https://github.com/" + project.getGithubRepo() + "/pull/" + number;
        return expected.equalsIgnoreCase(pullRequest.path("html_url").asString(""));
    }

    private static ResponseEntity<Map<String, String>> respond(HttpStatus code, String message) {
        return ResponseEntity.status(code).body(Map.of("message", message));
    }
}
