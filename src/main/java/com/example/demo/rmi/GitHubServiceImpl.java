package com.example.demo.rmi;

import com.example.demo.model.Project;
import com.example.demo.model.Task;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
import com.example.demo.service.TaskManagementService;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.time.LocalDate;
import java.util.List;

@Component
public class GitHubServiceImpl extends UnicastRemoteObject implements GitHubService {

    private final transient ProjectRepository projects;
    private final transient TaskRepository tasks;
    private final transient TaskManagementService taskManagement;

    public GitHubServiceImpl(ProjectRepository projects, TaskRepository tasks,
                             TaskManagementService taskManagement,
                             @Value("${rmi.service-port:1100}") int servicePort) throws RemoteException {
        super(servicePort, new LoopbackSocketFactory(), new LoopbackSocketFactory());
        this.projects = projects;
        this.tasks = tasks;
        this.taskManagement = taskManagement;
    }

    @Override
    public String ping() {
        return "Team Management RMI service is available";
    }

    @Override
    public List<TaskData> listTasks(long projectId) throws TaskOperationException {
        return taskManagement.list(projectId);
    }

    @Override
    public TaskData createTask(long projectId, String title, String assignee, LocalDate deadline, String actor)
            throws TaskOperationException {
        return taskManagement.create(projectId, title, assignee, deadline, actor);
    }

    @Override
    public TaskData createTaskWithPriority(long projectId, String title, String assignee, LocalDate deadline, String priority, String actor)
            throws TaskOperationException {
        return taskManagement.createWithPriority(projectId, title, assignee, deadline, priority, actor);
    }

    @Override
    public TaskData editTask(long projectId, long taskId, String title, String assignee, LocalDate deadline, String actor)
            throws TaskOperationException {
        return taskManagement.edit(projectId, taskId, title, assignee, deadline, actor);
    }

    @Override
    public TaskData editTaskWithPriority(long projectId, long taskId, String title, String assignee, LocalDate deadline, String priority, String actor)
            throws TaskOperationException {
        return taskManagement.editWithPriority(projectId, taskId, title, assignee, deadline, priority, actor);
    }

    @Override
    public TaskData updateTaskStatus(long projectId, long taskId, String status, String actor)
            throws TaskOperationException {
        return taskManagement.updateStatus(projectId, taskId, status, actor);
    }

    @Override
    public void connectRepository(long projectId, String repoFullName, String webhookSecret) throws RemoteException {
        if (repoFullName == null || !repoFullName.matches("[\\w.-]+/[\\w.-]+")) {
            throw new RemoteException("Repository must be in 'owner/name' form");
        }
        Project p = project(projectId);
        p.setGithubRepo(repoFullName);
        p.setWebhookSecret(webhookSecret == null || webhookSecret.isBlank() ? null : webhookSecret);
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
            if (!Long.valueOf(projectId).equals(task(taskId).getProjectId())) {
                throw new RemoteException("Task does not belong to the verified project");
            }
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
    public int updateStatusByPullRequest(long projectId, String pullRequestUrl, String status) {
        var linked = tasks.findByProjectIdAndPullRequestUrl(projectId, pullRequestUrl);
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
