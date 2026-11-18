package com.example.demo.controller;

import com.example.demo.model.Project;
import com.example.demo.model.Task;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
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

    public GitHubViewController(ProjectRepository projects, TaskRepository tasks) {
        this.projects = projects;
        this.tasks = tasks;
    }

    @GetMapping("/api/github/overview")
    public Overview overview() {
        List<ProjectView> p = projects.findAll().stream()
                .map((Project x) -> new ProjectView(x.getId(), x.getName(), x.getGithubRepo(), x.getGithubRepo() != null))
                .toList();
        List<TaskView> t = tasks.findAll().stream()
                .map((Task x) -> new TaskView(x.getId(), x.getTitle(), x.getStatus(), x.getPullRequestUrl(),
                        x.isReviewRequested(), x.getReviewer()))
                .toList();
        return new Overview(p, t);
    }
}
