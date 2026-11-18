package com.example.demo.rmi;

import com.example.demo.model.Project;
import com.example.demo.model.Task;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.security.MessageDigest;
import java.util.HexFormat;

@Component
public class GitHubServiceImpl extends UnicastRemoteObject implements GitHubService {

    private final transient ProjectRepository projects;
    private final transient TaskRepository tasks;

    public GitHubServiceImpl(ProjectRepository projects, TaskRepository tasks) throws RemoteException {
        super();
        this.projects = projects;
        this.tasks = tasks;
    }

    @Override
    public void connectRepository(long projectId, String repoFullName, String webhookSecret) throws RemoteException {
        if (repoFullName == null || !repoFullName.matches("[\\w.-]+/[\\w.-]+")) {
            throw new RemoteException("Repository must be in 'owner/name' form");
        }
        Project p = project(projectId);
        p.setGithubRepo(repoFullName);
        p.setWebhookSecret(webhookSecret);
        projects.save(p);
    }

    @Override
    public boolean verifySignature(long projectId, String payload, String signatureHeader) throws RemoteException {
        String secret = project(projectId).getWebhookSecret();
        if (secret == null || payload == null || signatureHeader == null) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = "sha256=" + HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    signatureHeader.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new RemoteException("Signature verification failed", e);
        }
    }

    @Override
    public String receiveWebhookEvent(long projectId, String eventType, String payload, String signatureHeader,
                                      long taskId) throws RemoteException {
        if (!verifySignature(projectId, payload, signatureHeader)) {
            throw new RemoteException("Invalid webhook signature");
        }
        String status = switch (eventType == null ? "" : eventType) {
            case "pull_request_opened" -> "IN_REVIEW";
            case "pull_request_merged" -> "DONE";
            case "pull_request_closed" -> "IN_PROGRESS";
            default -> null;
        };
        if (status != null) {
            autoUpdateTaskStatus(taskId, status);
        }
        return status;
    }

    @Override
    public void autoUpdateTaskStatus(long taskId, String status) throws RemoteException {
        Task t = task(taskId);
        t.setStatus(status);
        tasks.save(t);
    }

    /** Used by the webhook controller (not exposed over RMI). Returns how many tasks were updated. */
    public int updateStatusByPullRequest(String pullRequestUrl, String status) {
        var linked = tasks.findByPullRequestUrl(pullRequestUrl);
        linked.forEach(t -> t.setStatus(status));
        tasks.saveAll(linked);
        return linked.size();
    }

    @Override
    public void linkPullRequest(long taskId, String pullRequestUrl) throws RemoteException {
        Task t = task(taskId);
        t.setPullRequestUrl(pullRequestUrl);
        tasks.save(t);
    }

    @Override
    public void requestCodeReview(long taskId, String reviewer) throws RemoteException {
        Task t = task(taskId);
        if (t.getPullRequestUrl() == null) {
            throw new RemoteException("Task has no linked pull request");
        }
        t.setReviewer(reviewer);
        t.setReviewRequested(true);
        tasks.save(t);
    }

    private Project project(long id) throws RemoteException {
        return projects.findById(id).orElseThrow(() -> new RemoteException("Project not found: " + id));
    }

    private Task task(long id) throws RemoteException {
        return tasks.findById(id).orElseThrow(() -> new RemoteException("Task not found: " + id));
    }
}
