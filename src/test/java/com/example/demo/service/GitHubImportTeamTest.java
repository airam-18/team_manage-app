package com.example.demo.service;

import com.example.demo.model.Project;
import com.example.demo.model.ProjectMember;
import com.example.demo.model.Role;
import com.example.demo.model.User;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.TaskRepository;
import java.util.Optional;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class GitHubImportTeamTest {
    @Test
    void previewsAndImportsOnlySelectedCollaboratorsWithoutRemovingExistingMembers() {
        ProjectRepository projects = mock(ProjectRepository.class);
        ProjectMemberRepository members = mock(ProjectMemberRepository.class);
        ProjectTeamService teams = mock(ProjectTeamService.class);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        Project project = new Project();
        project.setId(1L);
        project.setGithubRepo("owner/repo");
        when(projects.findById(1L)).thenReturn(Optional.of(project));
        ProjectMember existing = new ProjectMember();
        existing.setLogin("Alice");
        when(members.findByProjectId(1L)).thenReturn(List.of(existing));
        when(members.findByProjectIdAndLoginIgnoreCase(1L, "alice")).thenReturn(Optional.of(existing));
        String people = """
                [{"id":1,"login":"alice","type":"User"},{"id":2,"login":"bob","type":"User"},
                 {"id":3,"login":"robot[bot]","type":"Bot"}]
                """;
        for (int i = 0; i < 2; i++) {
            server.expect(requestTo("https://api.github.com/repos/owner/repo/collaborators?per_page=100&page=1"))
                    .andRespond(withSuccess(people, MediaType.APPLICATION_JSON));
        }
        server.expect(requestTo("https://api.github.com/repos/owner/repo/issues?state=all&per_page=100&page=1"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.github.com/repos/owner/repo/pulls?state=all&per_page=100&page=1"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        User user = new User();
        user.setGithubToken("test-token");
        GitHubImportService service = new GitHubImportService(projects, mock(TaskRepository.class), members,
                mock(ActivityService.class), teams, mock(TaskNotificationService.class), builder);

        var preview = service.previewCollaborators(1L, user);
        assertEquals(2, preview.collaborators().size());
        assertTrue(preview.collaborators().get(0).alreadyMember());
        assertFalse(preview.collaborators().get(1).alreadyMember());
        assertEquals(1, service.importProject(1L, user, preview.repoFullName(), List.of(1L)).members());
        verify(members).save(existing);
        verify(members, never()).findByProjectIdAndLoginIgnoreCase(1L, "bob");
        verify(members, never()).delete(any());
        verify(teams).syncMembers(project);
        server.verify();
    }

    @Test
    void rejectsStaleSelectionsAndRepositoryChangesBeforeImporting() {
        ProjectRepository projects = mock(ProjectRepository.class);
        ProjectMemberRepository members = mock(ProjectMemberRepository.class);
        ProjectTeamService teams = mock(ProjectTeamService.class);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        Project project = new Project();
        project.setGithubRepo("owner/repo");
        when(projects.findById(1L)).thenReturn(Optional.of(project));
        User user = new User();
        user.setGithubToken("test-token");
        GitHubImportService service = new GitHubImportService(projects, mock(TaskRepository.class), members,
                mock(ActivityService.class), teams, mock(TaskNotificationService.class), builder);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.importProject(1L, user, "other/repo", List.of(1L))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.importProject(1L, user, "owner/repo", null)).getStatusCode());
        server.expect(requestTo("https://api.github.com/repos/owner/repo/collaborators?per_page=100&page=1"))
                .andRespond(withSuccess("[{\"id\":2,\"login\":\"bob\",\"type\":\"User\"}]", MediaType.APPLICATION_JSON));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.importProject(1L, user, "owner/repo", List.of(1L))).getStatusCode());
        verifyNoInteractions(members, teams);
        server.verify();
    }

    @Test
    void importsCollaboratorsAndSynchronizesLinkedTeam() {
        ProjectRepository projects = mock(ProjectRepository.class);
        ProjectMemberRepository members = mock(ProjectMemberRepository.class);
        TaskRepository tasks = mock(TaskRepository.class);
        ActivityService activity = mock(ActivityService.class);
        ProjectTeamService teamService = mock(ProjectTeamService.class);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        Project project = new Project();
        project.setId(1L);
        project.setTeamId(2L);
        project.setGithubRepo("owner/repo");
        User user = new User();
        user.setLogin("owner");
        user.setGithubToken("test-token");
        when(projects.findById(1L)).thenReturn(Optional.of(project));
        ProjectMember existing = new ProjectMember();
        existing.setLogin("Alice");
        existing.setProjectRole(Role.TEAM_LEAD);
        when(members.findByProjectIdAndLoginIgnoreCase(1L, "alice")).thenReturn(Optional.of(existing));
        server.expect(requestTo("https://api.github.com/repos/owner/repo/collaborators?per_page=100&page=1"))
                .andRespond(withSuccess("""
                        [{"id":1,"login":"alice","type":"User","avatar_url":"https://example.test/a"},
                         {"id":1,"login":"ALICE","type":"User"},
                         {"login":"assistant[bot]","type":"Bot"}]
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.github.com/repos/owner/repo/issues?state=all&per_page=100&page=1"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.github.com/repos/owner/repo/pulls?state=all&per_page=100&page=1"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        GitHubImportService service = new GitHubImportService(projects, tasks, members, activity, teamService, mock(TaskNotificationService.class), builder);
        var result = service.importProject(1L, user, "owner/repo", List.of(1L));
        org.junit.jupiter.api.Assertions.assertEquals(1, result.members());
        var captor = org.mockito.ArgumentCaptor.forClass(ProjectMember.class);
        verify(members).save(captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals("Alice", captor.getValue().getLogin());
        org.junit.jupiter.api.Assertions.assertEquals(Role.TEAM_LEAD, captor.getValue().getProjectRole());
        verify(teamService).syncMembers(project);
        server.verify();
    }

    @Test
    void importsCollaboratorsBeyondFivePages() {
        ProjectRepository projects = mock(ProjectRepository.class);
        ProjectMemberRepository members = mock(ProjectMemberRepository.class);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        Project project = new Project();
        project.setGithubRepo("owner/repo");
        when(projects.findById(1L)).thenReturn(Optional.of(project));
        for (int page = 1; page <= 6; page++) {
            String body = page < 6
                    ? "[" + java.util.stream.IntStream.range(0, 100)
                        .mapToObj(i -> "{\"id\":" + (i + 1) + ",\"login\":\"user" + i + "\",\"type\":\"User\"}")
                        .collect(java.util.stream.Collectors.joining(",")) + "]"
                    : "[{\"id\":101,\"login\":\"last\",\"type\":\"User\"}]";
            server.expect(requestTo("https://api.github.com/repos/owner/repo/collaborators?per_page=100&page=" + page))
                    .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
        }
        server.expect(requestTo("https://api.github.com/repos/owner/repo/issues?state=all&per_page=100&page=1"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.github.com/repos/owner/repo/pulls?state=all&per_page=100&page=1"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        User user = new User();
        user.setGithubToken("test-token");
        var result = new GitHubImportService(projects, mock(TaskRepository.class), members,
                mock(ActivityService.class), mock(ProjectTeamService.class), mock(TaskNotificationService.class), builder).importProject(1L, user, "owner/repo", List.of(101L));
        org.junit.jupiter.api.Assertions.assertEquals(1, result.members());
        verify(members).findByProjectIdAndLoginIgnoreCase(1L, "last");
        server.verify();
    }

    @Test
    void reportsGithubPermissionFailureWithoutSyncingTeam() {
        ProjectRepository projects = mock(ProjectRepository.class);
        ProjectTeamService teams = mock(ProjectTeamService.class);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        Project project = new Project();
        project.setGithubRepo("owner/repo");
        when(projects.findById(1L)).thenReturn(Optional.of(project));
        User user = new User();
        user.setGithubToken("test-token");
        server.expect(requestTo("https://api.github.com/repos/owner/repo/collaborators?per_page=100&page=1"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));
        GitHubImportService service = new GitHubImportService(projects, mock(TaskRepository.class),
                mock(ProjectMemberRepository.class), mock(ActivityService.class), teams, mock(TaskNotificationService.class), builder);
        ResponseStatusException error = org.junit.jupiter.api.Assertions.assertThrows(ResponseStatusException.class,
                () -> service.importProject(1L, user, "owner/repo", List.of()));
        org.junit.jupiter.api.Assertions.assertEquals(HttpStatus.BAD_GATEWAY, error.getStatusCode());
        verifyNoInteractions(teams);
        server.verify();
    }
}
