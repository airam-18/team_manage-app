package com.example.demo.service;

import com.example.demo.model.Task;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
import com.example.demo.rmi.TaskData;
import com.example.demo.rmi.TaskOperationException;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskManagementService {
    private static final Set<String> STATUSES = Set.of("TODO", "IN_PROGRESS", "IN_REVIEW", "DONE");
    private static final Set<String> PRIORITIES = Set.of("LOW", "MEDIUM", "HIGH");
    private final ProjectRepository projects;
    private final ProjectMemberRepository members;
    private final TaskRepository tasks;
    private final ActivityService activity;
    private final TaskNotificationService notifications;

    public TaskManagementService(ProjectRepository projects, ProjectMemberRepository members,
                                 TaskRepository tasks, ActivityService activity, TaskNotificationService notifications) {
        this.projects = projects;
        this.members = members;
        this.tasks = tasks;
        this.activity = activity;
        this.notifications = notifications;
    }

    private void requireProject(long projectId) throws TaskOperationException {
        if (!projects.existsById(projectId)) {
            throw new TaskOperationException(TaskOperationException.Reason.NOT_FOUND, "Project not found");
        }
    }

    private TaskData snapshot(Task task) {
        boolean overdue = task.getDeadline() != null && task.getDeadline().isBefore(LocalDate.now())
                && !"DONE".equals(task.getStatus());
        return new TaskData(task.getId(), task.getProjectId(), task.getTitle(), task.getStatus(), task.getKind(),
                task.getAssigneeLogin(), task.getDeadline(), task.getGithubUrl(), task.getGithubNumber(),
                task.getReviewer(), overdue, priorityOf(task));
    }

    @Transactional(readOnly = true)
    public List<TaskData> list(long projectId) throws TaskOperationException {
        requireProject(projectId);
        return tasks.findByProjectId(projectId).stream().map(this::snapshot).toList();
    }

    @Transactional(rollbackFor = TaskOperationException.class)
    public TaskData create(long projectId, String title, String assignee, LocalDate deadline, String actor)
            throws TaskOperationException {
        return createWithPriority(projectId, title, assignee, deadline, null, actor);
    }

    @Transactional(rollbackFor = TaskOperationException.class)
    public TaskData createWithPriority(long projectId, String title, String assignee, LocalDate deadline, String priority, String actor)
            throws TaskOperationException {
        requireProject(projectId);
        String login = validateFields(projectId, title, assignee);
        String validatedPriority = validatePriority(priority == null ? "MEDIUM" : priority);
        Task task = new Task();
        task.setProjectId(projectId);
        task.setTitle(title.trim());
        task.setKind("TASK");
        task.setStatus("TODO");
        task.setAssigneeLogin(login);
        task.setDeadline(deadline);
        task.setPriority(validatedPriority);
        task = tasks.save(task);
        notifications.assignmentChanged(task, null);
        activity.record(projectId, task.getId(), actor, "TASK_CREATED", "Created task " + task.getTitle());
        return snapshot(task);
    }

    private String priorityOf(Task task) {
        return task.getPriority() == null && "TASK".equals(task.getKind()) ? "MEDIUM" : task.getPriority();
    }

    private String validatePriority(String priority) throws TaskOperationException {
        if (!PRIORITIES.contains(priority)) {
            throw new TaskOperationException(TaskOperationException.Reason.INVALID, "Invalid task priority");
        }
        return priority;
    }

    private String validateFields(long projectId, String title, String assignee) throws TaskOperationException {
        if (title == null || title.isBlank() || title.trim().length() > 255) {
            throw new TaskOperationException(TaskOperationException.Reason.INVALID, "Title must be 1 to 255 characters");
        }
        String login = assignee == null || assignee.isBlank() ? null : assignee.trim();
        if (login != null && members.findByProjectIdAndLoginIgnoreCase(projectId, login).isEmpty()) {
            throw new TaskOperationException(TaskOperationException.Reason.INVALID, "Assignee must be a project member");
        }
        return login;
    }

    private Task requireManualTask(long projectId, long taskId) throws TaskOperationException {
        requireProject(projectId);
        Task task = tasks.findById(taskId).orElseThrow(() ->
                new TaskOperationException(TaskOperationException.Reason.NOT_FOUND, "Task not found"));
        if (!Long.valueOf(projectId).equals(task.getProjectId())) {
            throw new TaskOperationException(TaskOperationException.Reason.NOT_FOUND, "Task not found in project");
        }
        if (!"TASK".equals(task.getKind())) {
            throw new TaskOperationException(TaskOperationException.Reason.INVALID,
                    "Imported GitHub items must be updated on GitHub");
        }
        return task;
    }

    @Transactional(rollbackFor = TaskOperationException.class)
    public TaskData edit(long projectId, long taskId, String title, String assignee, LocalDate deadline, String actor)
            throws TaskOperationException {
        return editWithPriority(projectId, taskId, title, assignee, deadline, null, actor);
    }

    @Transactional(rollbackFor = TaskOperationException.class)
    public TaskData editWithPriority(long projectId, long taskId, String title, String assignee, LocalDate deadline,
                                     String priority, String actor) throws TaskOperationException {
        Task task = requireManualTask(projectId, taskId);
        String login = validateFields(projectId, title, assignee);
        String validatedPriority = priority == null ? priorityOf(task) : validatePriority(priority);
        String trimmedTitle = title.trim();
        if (!trimmedTitle.equals(task.getTitle()) || !Objects.equals(login, task.getAssigneeLogin())
                || !Objects.equals(deadline, task.getDeadline()) || !Objects.equals(validatedPriority, priorityOf(task))) {
            String previousAssignee = task.getAssigneeLogin();
            if (!Objects.equals(deadline, task.getDeadline()) || !TaskNotificationService.sameAssignee(login, previousAssignee)) {
                task.setLastDeadlineNotice(null);
            }
            task.setTitle(trimmedTitle);
            task.setAssigneeLogin(login);
            task.setDeadline(deadline);
            task.setPriority(validatedPriority);
            tasks.save(task);
            notifications.assignmentChanged(task, previousAssignee);
            activity.record(projectId, taskId, actor, "TASK_UPDATED", "Updated task " + trimmedTitle);
        }
        return snapshot(task);
    }

    @Transactional(rollbackFor = TaskOperationException.class)
    public TaskData updateStatus(long projectId, long taskId, String status, String actor)
            throws TaskOperationException {
        Task task = requireManualTask(projectId, taskId);
        if (status == null || !STATUSES.contains(status)) {
            throw new TaskOperationException(TaskOperationException.Reason.INVALID, "Invalid task status");
        }
        if (!status.equals(task.getStatus())) {
            if ("DONE".equals(task.getStatus())) task.setLastDeadlineNotice(null);
            task.setStatus(status);
            tasks.save(task);
            activity.record(projectId, taskId, actor, "TASK_STATUS_CHANGED",
                    "Changed " + task.getTitle() + " to " + status);
        }
        return snapshot(task);
    }
}
