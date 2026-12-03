package com.example.demo.controller;

import com.example.demo.model.Project;
import com.example.demo.model.ProjectMember;
import com.example.demo.model.Role;
import com.example.demo.model.Task;
import com.example.demo.model.User;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
import com.example.demo.service.ProjectAccessService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class GitHubViewController {

    public record ProjectView(Long id, String name, String githubRepo, boolean connected) {}

    public record TaskView(long id, String title, String status, String pullRequestUrl,
                           boolean reviewRequested, String reviewer) {}

    public record Overview(List<ProjectView> projects, List<TaskView> tasks) {}

    private final ProjectRepository projects;
    private final TaskRepository tasks;
    private final ProjectMemberRepository members;
    private final ProjectAccessService access;

    public GitHubViewController(ProjectRepository projects, TaskRepository tasks,
                                ProjectMemberRepository members, ProjectAccessService access) {
        this.projects = projects;
        this.tasks = tasks;
        this.members = members;
        this.access = access;
    }

    @GetMapping("/api/github/overview")
    public Overview overview(@AuthenticationPrincipal OAuth2User principal) {
        User user = access.current(principal);
        List<Project> visibleProjects = user.getRole() == Role.ADMIN
                ? projects.findAll()
                : projects.findAllById(members.findByLoginIgnoreCase(user.getLogin()).stream()
                        .map(ProjectMember::getProjectId).toList());
        List<ProjectView> p = visibleProjects.stream()
                .map((Project x) -> new ProjectView(x.getId(), x.getName(), x.getGithubRepo(), x.getGithubRepo() != null))
                .toList();
        List<TaskView> t = visibleProjects.stream()
                .flatMap(project -> tasks.findByProjectId(project.getId()).stream())
                .map((Task x) -> new TaskView(x.getId(), x.getTitle(), x.getStatus(), x.getPullRequestUrl(),
                        x.isReviewRequested(), x.getReviewer()))
                .toList();
        return new Overview(p, t);
    }
}
