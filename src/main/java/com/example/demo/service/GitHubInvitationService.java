package com.example.demo.service;

import com.example.demo.model.Project;
import com.example.demo.model.User;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

@Service
public class GitHubInvitationService {
    public record Result(String login, String avatarUrl, String status) {}

    private final RestClient.Builder builder;

    @Autowired
    public GitHubInvitationService() {
        this(RestClient.builder());
    }

    GitHubInvitationService(RestClient.Builder builder) {
        this.builder = builder;
    }

    public Result invite(Project project, User actor, String login, String permission) {
        String repo = project.getGithubRepo();
        if (repo == null || !repo.matches("[\\w.-]+/[\\w.-]+")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Project has no connected GitHub repository");
        }
        if (login == null || !login.matches("[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid GitHub login");
        }
        if (!"read".equals(permission) && !"write".equals(permission)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose read or write permission");
        }
        if (actor.getGithubToken() == null || actor.getGithubToken().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No GitHub token; sign in again");
        }
        RestClient github = builder.clone().baseUrl("https://api.github.com")
                .defaultHeader("Authorization", "Bearer " + actor.getGithubToken())
                .defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .build();
        try {
            JsonNode repository = github.get().uri("/repos/" + repo).retrieve().body(JsonNode.class);
            if (repository == null || !repository.path("permissions").path("admin").asBoolean(false)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "GitHub repository administrator access is required");
            }
            String ownerType = repository.path("owner").path("type").asString("");
            if (!"Organization".equals(ownerType) && !"User".equals(ownerType)) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub returned an unknown repository owner type");
            }
            if ("User".equals(ownerType) && "read".equals(permission)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Personal GitHub repositories do not support read-only collaborator invitations; choose write or use an organization repository");
            }
            JsonNode person = github.get().uri("/users/" + login).retrieve().body(JsonNode.class);
            if (person == null || !"User".equals(person.path("type").asString("")) ||
                    person.path("id").asLong(0) <= 0 || !login.equalsIgnoreCase(person.path("login").asString(""))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "GitHub account not found or is not a user");
            }
            String canonicalLogin = person.path("login").asString();
            String avatar = person.path("avatar_url").asString(null);
            try {
                github.get().uri("/repos/" + repo + "/collaborators/" + canonicalLogin).retrieve().toBodilessEntity();
                return new Result(canonicalLogin, avatar, "existing");
            } catch (RestClientResponseException e) {
                if (e.getStatusCode().value() != 404) throw e;
            }
            for (int page = 1; ; page++) {
                JsonNode invitations = github.get().uri("/repos/" + repo + "/invitations?per_page=100&page=" + page)
                        .retrieve().body(JsonNode.class);
                if (invitations == null || !invitations.isArray()) {
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub returned an invalid invitations list");
                }
                for (JsonNode invitation : invitations) {
                    if (canonicalLogin.equalsIgnoreCase(invitation.path("invitee").path("login").asString(""))) {
                        return new Result(canonicalLogin, avatar, "pending");
                    }
                }
                if (invitations.size() < 100) break;
            }
            Map<String, String> body = "Organization".equals(ownerType)
                    ? Map.of("permission", "read".equals(permission) ? "pull" : "push") : Map.of();
            int status = github.put().uri("/repos/" + repo + "/collaborators/" + canonicalLogin)
                    .body(body).retrieve().toBodilessEntity().getStatusCode().value();
            if (status != 201 && status != 204) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub returned an unexpected invitation status");
            }
            return new Result(canonicalLogin, avatar, status == 201 ? "invited" : "existing");
        } catch (RestClientResponseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "GitHub rejected the request (" + e.getStatusCode().value() + "); check repository permissions and organization policies", e);
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Could not reach GitHub; check the repository invitations before retrying", e);
        }
    }
}
