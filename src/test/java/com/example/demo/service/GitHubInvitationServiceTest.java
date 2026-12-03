package com.example.demo.service;

import com.example.demo.model.Project;
import com.example.demo.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GitHubInvitationServiceTest {
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final GitHubInvitationService service = new GitHubInvitationService(builder);
    private final Project project = new Project();
    private final User actor = new User();

    GitHubInvitationServiceTest() {
        project.setGithubRepo("owner/repo");
        actor.setGithubToken("test-token");
    }

    private void repository(String type) {
        server.expect(requestTo("https://api.github.com/repos/owner/repo"))
                .andRespond(withSuccess("{\"owner\":{\"type\":\"" + type + "\"},\"permissions\":{\"admin\":true}}",
                        MediaType.APPLICATION_JSON));
    }

    private void person() {
        server.expect(requestTo("https://api.github.com/users/alice"))
                .andRespond(withSuccess("{\"id\":42,\"login\":\"Alice\",\"type\":\"User\",\"avatar_url\":\"avatar\"}",
                        MediaType.APPLICATION_JSON));
    }

    @Test
    void invitesOrganizationCollaboratorWithSelectedReadPermission() {
        repository("Organization");
        person();
        server.expect(requestTo("https://api.github.com/repos/owner/repo/collaborators/Alice"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo("https://api.github.com/repos/owner/repo/invitations?per_page=100&page=1"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.github.com/repos/owner/repo/collaborators/Alice"))
                .andExpect(method(HttpMethod.PUT)).andExpect(content().json("{\"permission\":\"pull\"}"))
                .andRespond(withStatus(HttpStatus.CREATED));
        var result = service.invite(project, actor, "alice", "read");
        assertEquals("Alice", result.login());
        assertEquals("invited", result.status());
        server.verify();
    }

    @Test
    void personalRepoRejectsReadBeforeSendingAnInvitation() {
        repository("User");
        var error = assertThrows(ResponseStatusException.class, () -> service.invite(project, actor, "alice", "read"));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertTrue(error.getReason().contains("read-only"));
        server.verify();
    }

    @Test
    void personalRepoInviteDoesNotSendUnsupportedPermission() {
        repository("User");
        person();
        server.expect(requestTo("https://api.github.com/repos/owner/repo/collaborators/Alice"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo("https://api.github.com/repos/owner/repo/invitations?per_page=100&page=1"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.github.com/repos/owner/repo/collaborators/Alice"))
                .andExpect(method(HttpMethod.PUT)).andExpect(content().json("{}"))
                .andRespond(withStatus(HttpStatus.CREATED));
        assertEquals("invited", service.invite(project, actor, "alice", "write").status());
        server.verify();
    }

    @Test
    void doesNotChangeExistingCollaboratorOrPendingInvitationPermissions() {
        repository("Organization");
        person();
        server.expect(requestTo("https://api.github.com/repos/owner/repo/collaborators/Alice"))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        assertEquals("existing", service.invite(project, actor, "alice", "write").status());
        server.verify();
    }

    @Test
    void preservesPendingInvitationInsteadOfChangingIt() {
        repository("Organization");
        person();
        server.expect(requestTo("https://api.github.com/repos/owner/repo/collaborators/Alice"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo("https://api.github.com/repos/owner/repo/invitations?per_page=100&page=1"))
                .andRespond(withSuccess("[{\"invitee\":{\"login\":\"alice\"}}]", MediaType.APPLICATION_JSON));
        assertEquals("pending", service.invite(project, actor, "alice", "write").status());
        server.verify();
    }

    @Test
    void refusesWhenActorIsNotGithubAdmin() {
        server.expect(requestTo("https://api.github.com/repos/owner/repo"))
                .andRespond(withSuccess("{\"owner\":{\"type\":\"Organization\"},\"permissions\":{\"admin\":false}}",
                        MediaType.APPLICATION_JSON));
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ResponseStatusException.class, () -> service.invite(project, actor, "alice", "write")).getStatusCode());
        server.verify();
    }
}
