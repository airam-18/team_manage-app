package com.example.demo.service;

import com.example.demo.model.Project;
import com.example.demo.model.ProjectMember;
import com.example.demo.model.Task;
import com.example.demo.model.User;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

/** Imports repository members, issues and pull requests using the signed-in user's GitHub token. */
@Service
public class GitHubImportService {

    public record ImportResult(int members, int issues, int pullRequests) {}
    public record Collaborator(long id, String login, String avatarUrl, boolean alreadyMember) {}
    public record CollaboratorPreview(String repoFullName, List<Collaborator> collaborators) {}

    private final ProjectRepository projects;
    private final TaskRepository tasks;
    private final ProjectMemberRepository members;
    private final ActivityService activity;
    private final ProjectTeamService projectTeams;
    private final TaskNotificationService notifications;
    private final RestClient.Builder restClientBuilder;

    @Autowired
    public GitHubImportService(ProjectRepository projects, TaskRepository tasks, ProjectMemberRepository members,
                               ActivityService activity, ProjectTeamService projectTeams, TaskNotificationService notifications) {
        this(projects, tasks, members, activity, projectTeams, notifications, RestClient.builder());
    }

    GitHubImportService(ProjectRepository projects, TaskRepository tasks, ProjectMemberRepository members,
                        ActivityService activity, ProjectTeamService projectTeams, TaskNotificationService notifications,
                        RestClient.Builder restClientBuilder) {
        this.projects = projects;
        this.tasks = tasks;
        this.members = members;
        this.activity = activity;
        this.projectTeams = projectTeams;
        this.notifications = notifications;
        this.restClientBuilder = restClientBuilder;
    }

    public List<String> listRepos(User user) {
        List<String> names = new ArrayList<>();
        for (JsonNode r : getPages(client(user), "/user/repos?per_page=100&sort=updated")) {
            names.add(r.path("full_name").asString());
        }
        return names;
    }

    public CollaboratorPreview previewCollaborators(Long projectId, User user) {
        Project project = requireConnectedProject(projectId);
        Map<Long, JsonNode> people = collaborators(client(user), project.getGithubRepo());
        Set<String> existing = new HashSet<>();
        for (ProjectMember member : members.findByProjectId(projectId)) {
            if (member.getLogin() != null) existing.add(member.getLogin().toLowerCase(Locale.ROOT));
        }
        List<Collaborator> preview = people.entrySet().stream().map(entry -> {
            JsonNode person = entry.getValue();
            String login = person.path("login").asString();
            return new Collaborator(entry.getKey(), login, person.path("avatar_url").asString(null),
                    existing.contains(login.toLowerCase(Locale.ROOT)));
        }).toList();
        return new CollaboratorPreview(project.getGithubRepo(), preview);
    }

    @Transactional
    public ImportResult importProject(Long projectId, User user, String expectedRepo, List<Long> selectedIds) {
        Project project = requireConnectedProject(projectId);
        String repo = project.getGithubRepo();
        if (expectedRepo == null || !repo.equalsIgnoreCase(expectedRepo)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Repository changed; review collaborators again");
        }
        if (selectedIds == null || selectedIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose collaborators before importing");
        }
        RestClient gh = client(user);
        Map<Long, JsonNode> people = collaborators(gh, repo);
        Set<Long> selected = new HashSet<>(selectedIds);
        if (!people.keySet().containsAll(selected)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Collaborators changed; review them again before importing");
        }
        int memberCount = selected.size();
        for (Map.Entry<Long, JsonNode> entry : people.entrySet()) {
            if (!selected.contains(entry.getKey())) continue;
            JsonNode c = entry.getValue();
            String login = c.path("login").asString();
            ProjectMember m = members.findByProjectIdAndLoginIgnoreCase(projectId, login).orElseGet(ProjectMember::new);
            m.setProjectId(projectId);
            if (m.getLogin() == null) m.setLogin(login);
            m.setAvatarUrl(c.path("avatar_url").asString(null));
            members.save(m);
        }

        int issueCount = 0;
        for (JsonNode i : getPages(gh, "/repos/" + repo + "/issues?state=all&per_page=100")) {
            if (i.has("pull_request")) continue;
            Task t = upsert(projectId, "ISSUE", i.path("number").asInt());
            String previousAssignee = t.getAssigneeLogin();
            String previousStatus = t.getStatus();
            t.setTitle(i.path("title").asString());
            t.setGithubUrl(i.path("html_url").asString());
            t.setAssigneeLogin(i.path("assignee").path("login").asString(null));
            boolean open = "open".equals(i.path("state").asString());
            t.setStatus(!open ? "DONE" : t.getAssigneeLogin() != null ? "IN_PROGRESS" : "TODO");
            if (!TaskNotificationService.sameAssignee(previousAssignee, t.getAssigneeLogin())
                    || ("DONE".equals(previousStatus) && !"DONE".equals(t.getStatus()))) t.setLastDeadlineNotice(null);
            tasks.save(t);
            notifications.assignmentChanged(t, previousAssignee);
            issueCount++;
        }

        int prCount = 0;
        for (JsonNode p : getPages(gh, "/repos/" + repo + "/pulls?state=all&per_page=100")) {
            Task t = upsert(projectId, "PULL_REQUEST", p.path("number").asInt());
            String previousAssignee = t.getAssigneeLogin();
            String previousStatus = t.getStatus();
            t.setTitle(p.path("title").asString());
            t.setGithubUrl(p.path("html_url").asString());
            t.setPullRequestUrl(p.path("html_url").asString());
            t.setAssigneeLogin(p.path("user").path("login").asString(null));
            boolean open = "open".equals(p.path("state").asString());
            boolean merged = p.hasNonNull("merged_at");
            t.setStatus(open ? "IN_REVIEW" : merged ? "DONE" : "IN_PROGRESS");
            if (!TaskNotificationService.sameAssignee(previousAssignee, t.getAssigneeLogin())
                    || ("DONE".equals(previousStatus) && !"DONE".equals(t.getStatus()))) t.setLastDeadlineNotice(null);
            if (open && p.path("requested_reviewers").size() > 0) {
                t.setReviewRequested(true);
                t.setReviewer(p.path("requested_reviewers").get(0).path("login").asString());
            }
            tasks.save(t);
            notifications.assignmentChanged(t, previousAssignee);
            prCount++;
        }
        projectTeams.syncMembers(project);
        activity.record(projectId, null, user.getLogin(), "GITHUB_IMPORT",
                "Imported " + memberCount + " members, " + issueCount + " issues and " + prCount + " pull requests");
        return new ImportResult(memberCount, issueCount, prCount);
    }

    private Project requireConnectedProject(Long projectId) {
        Project project = projects.findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        String repo = project.getGithubRepo();
        if (repo == null || !repo.matches("[\\w.-]+/[\\w.-]+")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Project has no connected repository");
        }
        return project;
    }

    private Map<Long, JsonNode> collaborators(RestClient gh, String repo) {
        Map<Long, JsonNode> people = new LinkedHashMap<>();
        for (JsonNode person : getPages(gh, "/repos/" + repo + "/collaborators?per_page=100")) {
            if ("Bot".equalsIgnoreCase(person.path("type").asString(""))) continue;
            if (person.path("login").asString("").isBlank() || person.path("id").asLong(0) <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub returned a collaborator without an ID or login");
            }
            people.putIfAbsent(person.path("id").asLong(), person);
        }
        return people;
    }

    private Task upsert(Long projectId, String kind, int number) {
        return tasks.findByProjectIdAndKindAndGithubNumber(projectId, kind, number).orElseGet(() -> {
            Task t = new Task();
            t.setProjectId(projectId);
            t.setKind(kind);
            t.setGithubNumber(number);
            return t;
        });
    }

    private RestClient client(User user) {
        if (user.getGithubToken() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No GitHub token; sign in again");
        }
        return restClientBuilder.clone()
                .baseUrl("https://api.github.com")
                .defaultHeader("Authorization", "Bearer " + user.getGithubToken())
                .defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .build();
    }

    private List<JsonNode> getPages(RestClient gh, String path) {
        List<JsonNode> all = new ArrayList<>();
        try {
            for (int page = 1; ; page++) {
                var response = gh.get().uri(path + "&page=" + page).retrieve().toEntity(JsonNode.class);
                if (response.getStatusCode().value() == 202) {
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub is preparing data; retry the import shortly");
                }
                JsonNode body = response.getBody();
                if (body == null || !body.isArray()) {
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub returned an invalid list for " + path);
                }
                if (body.size() == 0) break;
                body.forEach(all::add);
                if (body.size() < 100) break;
            }
        } catch (RestClientResponseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub API error for " + path + ": " + e.getStatusCode());
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not reach GitHub for " + path, e);
        }
        return all;
    }
}
