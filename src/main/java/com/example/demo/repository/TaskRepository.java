package com.example.demo.repository;

import com.example.demo.model.Task;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TaskRepository extends JpaRepository<Task, Long> {
    List<Task> findByProjectIdAndPullRequestUrl(Long projectId, String pullRequestUrl);
    List<Task> findByProjectId(Long projectId);
    List<Task> findByReviewerAndReviewRequestedTrue(String reviewer);
    List<Task> findByDeadlineLessThanEqualAndStatusNotAndAssigneeLoginIsNotNull(java.time.LocalDate date, String status);
    Optional<Task> findByProjectIdAndKindAndGithubNumber(Long projectId, String kind, Integer githubNumber);
}
