package com.example.demo.controller;

import com.example.demo.model.Message;
import com.example.demo.model.Project;
import com.example.demo.model.ReviewRecord;
import com.example.demo.model.Task;
import com.example.demo.model.User;
import com.example.demo.repository.MessageRepository;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.ReviewRecordRepository;
import com.example.demo.service.ActivityService;
import com.example.demo.repository.TaskRepository;
import com.example.demo.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/** Review requests and decisions, mirrored to GitHub with the acting user's own token. */
@RestController
@RequestMapping("/api")
public class ReviewController {

    public record ReviewRequest(String reviewer) {}
    public record ReviewDecision(String decision, String body) {}

    private final TaskRepository tasks;
    private final ProjectRepository projects;
    private final ProjectMemberRepository members;
    private final UserRepository users;
    private final MessageRepository messages;
    private final ReviewRecordRepository records;
    private final ActivityService activity;

    public ReviewController(TaskRepository tasks, ProjectRepository projects, ProjectMemberRepository members,
                            UserRepository users, MessageRepository messages,
                            ReviewRecordRepository records, ActivityService activity) {
        this.tasks = tasks;
        this.projects = projects;
        this.members = members;
        this.users = users;
        this.messages = messages;
        this.records = records;
        this.activity = activity;
    }

    private User current(OAuth2User principal) {
        Long id = ((Number) principal.getAttribute("appUserId")).longValue();
        return users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    private Task pullRequestTask(Long id, User me) {
        Task t = tasks.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!"PULL_REQUEST".equals(t.getKind()) || t.getProjectId() == null || t.getGithubNumber() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Task is not an imported pull request");
        }
        if (members.findByProjectIdAndLoginIgnoreCase(t.getProjectId(), me.getLogin()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not a project member");
        }
        return t;
    }

    private String repo(Task t) {
        Project p = projects.findById(t.getProjectId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        return p.getGithubRepo();
    }

    private RestClient github(User user) {
        if (user.getGithubToken() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No GitHub token; sign in again");
        }
        return RestClient.builder()
                .baseUrl("https://api.github.com")
                .defaultHeader("Authorization", "Bearer " + user.getGithubToken())
                .defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .build();
    }

    private void notify(String from, String to, String text) {
        if (to == null || to.equalsIgnoreCase(from)) return;
        Message m = new Message();
        m.setSenderLogin(from);
        m.setRecipientLogin(to);
        m.setBody(text);
        messages.save(m);
    }

    @PostMapping("/tasks/{id}/review-request")
    public Task requestReview(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id,
                              @RequestBody ReviewRequest req) {
        User me = current(principal);
        Task t = pullRequestTask(id, me);
        if (req.reviewer() == null || members.findByProjectIdAndLoginIgnoreCase(t.getProjectId(), req.reviewer()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reviewer must be a project member");
        }
        try {
            github(me).post()
                    .uri("/repos/" + repo(t) + "/pulls/" + t.getGithubNumber() + "/requested_reviewers")
                    .body(Map.of("reviewers", List.of(req.reviewer())))
                    .retrieve().toBodilessEntity();
        } catch (RestClientResponseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub rejected the request: " + e.getStatusCode());
        }
        t.setReviewRequested(true);
        t.setReviewer(req.reviewer());
        t.setReviewState("PENDING");
        t.setStatus("IN_REVIEW");
        tasks.save(t);
        ReviewRecord rec = new ReviewRecord();
        rec.setTaskId(t.getId());
        rec.setProjectId(t.getProjectId());
        rec.setRequestedBy(me.getLogin());
        rec.setReviewer(req.reviewer());
        records.save(rec);
        activity.record(t.getProjectId(), t.getId(), me.getLogin(), "REVIEW_REQUESTED",
                "Requested review from " + req.reviewer() + " on " + t.getTitle());
        notify(me.getLogin(), req.reviewer(), "Please review \"" + t.getTitle() + "\": " + t.getGithubUrl());
        return t;
    }

    @PostMapping("/tasks/{id}/review-decision")
    public Task submitReview(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id,
                             @RequestBody ReviewDecision req) {
        User me = current(principal);
        Task t = pullRequestTask(id, me);
        if (t.getReviewer() == null || !t.getReviewer().equalsIgnoreCase(me.getLogin())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the requested reviewer can review");
        }
        String event = req.decision() == null ? "" : req.decision().toUpperCase();
        if (!List.of("APPROVE", "REQUEST_CHANGES", "COMMENT").contains(event)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "decision must be APPROVE, REQUEST_CHANGES or COMMENT");
        }
        try {
            github(me).post()
                    .uri("/repos/" + repo(t) + "/pulls/" + t.getGithubNumber() + "/reviews")
                    .body(Map.of("event", event, "body", req.body() == null ? "" : req.body()))
                    .retrieve().toBodilessEntity();
        } catch (RestClientResponseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub rejected the review: " + e.getStatusCode());
        }
        applyState(t, event.equals("APPROVE") ? "APPROVED" : event.equals("REQUEST_CHANGES") ? "CHANGES_REQUESTED" : "COMMENTED");
        tasks.save(t);
        ReviewRecord rec = records.findFirstByTaskIdAndStateOrderByRequestedAtDesc(t.getId(), "PENDING")
                .orElseGet(ReviewRecord::new);
        rec.setTaskId(t.getId());
        rec.setProjectId(t.getProjectId());
        rec.setReviewer(me.getLogin());
        rec.setState(t.getReviewState());
        rec.setComment(req.body());
        rec.setDecidedAt(java.time.Instant.now());
        records.save(rec);
        activity.record(t.getProjectId(), t.getId(), me.getLogin(), "REVIEW_DECIDED",
                me.getLogin() + " " + t.getReviewState() + " on " + t.getTitle());
        notify(me.getLogin(), t.getAssigneeLogin(),
                "Review on \"" + t.getTitle() + "\": " + t.getReviewState()
                        + (req.body() == null || req.body().isBlank() ? "" : " - " + req.body()));
        return t;
    }

    static void applyState(Task t, String state) {
        t.setReviewState(state);
        if ("APPROVED".equals(state) || "CHANGES_REQUESTED".equals(state)) {
            t.setReviewRequested(false);
        }
    }

    @GetMapping("/me/reviews")
    public List<Task> myReviews(@AuthenticationPrincipal OAuth2User principal) {
        return tasks.findByReviewerAndReviewRequestedTrue(current(principal).getLogin());
    }
}
