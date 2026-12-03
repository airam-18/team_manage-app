package com.example.demo.controller;

import com.example.demo.model.ProjectMember;
import com.example.demo.model.Task;
import com.example.demo.model.User;
import com.example.demo.model.Role;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.TaskRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.ProjectAccessService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
public class ProgressController {

    public record TaskItem(long id, Long projectId, String kind, Integer githubNumber, String title,
                           String status, String githubUrl, String assigneeLogin, String reviewer,
                           LocalDate deadline, boolean overdue, String priority) {
        static TaskItem of(Task t) {
            boolean overdue = t.getDeadline() != null && t.getDeadline().isBefore(LocalDate.now())
                    && !"DONE".equals(t.getStatus());
            return new TaskItem(t.getId(), t.getProjectId(), t.getKind(), t.getGithubNumber(), t.getTitle(),
                    t.getStatus(), t.getGithubUrl(), t.getAssigneeLogin(), t.getReviewer(), t.getDeadline(), overdue,
                    t.getPriority());
        }
    }

    public record Progress(Long projectId, String name, String githubRepo, int total, Map<String, Long> byStatus,
                           int percentDone, long openPullRequests, long overdue) {}

    public record MemberStatus(String login, String avatarUrl, String appRole, long inProgress, long todo,
                               long pendingReviews, List<TaskItem> currentWork) {}

    public record MyTasks(List<TaskItem> assigned, List<TaskItem> reviewsRequested) {}

    private final TaskRepository tasks;
    private final ProjectMemberRepository members;
    private final UserRepository users;
    private final ProjectAccessService access;

    public ProgressController(TaskRepository tasks,
                              ProjectMemberRepository members, UserRepository users, ProjectAccessService access) {
        this.tasks = tasks;
        this.members = members;
        this.users = users;
        this.access = access;
    }

    @GetMapping("/projects/{id}/progress")
    public Progress progress(@PathVariable Long id, @AuthenticationPrincipal OAuth2User principal) {
        var project = access.requireVisible(id, access.current(principal));
        List<Task> all = tasks.findByProjectId(id);
        Map<String, Long> byStatus = all.stream()
                .collect(Collectors.groupingBy(t -> Objects.toString(t.getStatus(), "UNKNOWN"), Collectors.counting()));
        long done = byStatus.getOrDefault("DONE", 0L);
        int percent = all.isEmpty() ? 0 : (int) Math.round(100.0 * done / all.size());
        long openPrs = all.stream()
                .filter(t -> "PULL_REQUEST".equals(t.getKind()) && "IN_REVIEW".equals(t.getStatus())).count();
        long overdue = all.stream().filter(t -> TaskItem.of(t).overdue()).count();
        return new Progress(id, project.getName(), project.getGithubRepo(), all.size(), byStatus,
                percent, openPrs, overdue);
    }

    @GetMapping("/projects/{id}/team")
    public List<MemberStatus> team(@PathVariable Long id, @AuthenticationPrincipal OAuth2User principal) {
        access.requireVisible(id, access.current(principal));
        List<Task> all = tasks.findByProjectId(id);
        Map<String, User> appUsers = users.findAll().stream()
                .filter(u -> u.getLogin() != null)
                .collect(Collectors.toMap(User::getLogin, Function.identity(), (a, b) -> a));

        return members.findByProjectId(id).stream().map((ProjectMember m) -> {
            List<Task> mine = all.stream()
                    .filter(t -> m.getLogin().equals(t.getAssigneeLogin()) && !"DONE".equals(t.getStatus())).toList();
            long inProgress = mine.stream().filter(t -> "IN_PROGRESS".equals(t.getStatus())).count();
            long todo = mine.stream().filter(t -> "TODO".equals(t.getStatus())).count();
            long reviews = all.stream()
                    .filter(t -> m.getLogin().equals(t.getReviewer()) && "IN_REVIEW".equals(t.getStatus())).count();
            User u = appUsers.get(m.getLogin());
            return new MemberStatus(m.getLogin(), m.getAvatarUrl(), u == null ? null : u.getRole().name(),
                    inProgress, todo, reviews, mine.stream().map(TaskItem::of).toList());
        }).toList();
    }

    @GetMapping("/me/tasks")
    public MyTasks myTasks(@AuthenticationPrincipal OAuth2User principal) {
        Long id = ((Number) principal.getAttribute("appUserId")).longValue();
        User user = users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        String login = user.getLogin();
        var visibleProjects = members.findByLoginIgnoreCase(login).stream()
                .map(ProjectMember::getProjectId).collect(Collectors.toSet());
        List<Task> all = tasks.findAll();
        List<TaskItem> assigned = all.stream()
                .filter(t -> user.getRole() == Role.ADMIN || visibleProjects.contains(t.getProjectId()))
                .filter(t -> login.equalsIgnoreCase(t.getAssigneeLogin()) && !"DONE".equals(t.getStatus()))
                .map(TaskItem::of).toList();
        List<TaskItem> reviews = all.stream()
                .filter(t -> user.getRole() == Role.ADMIN || visibleProjects.contains(t.getProjectId()))
                .filter(t -> login.equalsIgnoreCase(t.getReviewer()) && "IN_REVIEW".equals(t.getStatus()))
                .map(TaskItem::of).toList();
        return new MyTasks(assigned, reviews);
    }
}
