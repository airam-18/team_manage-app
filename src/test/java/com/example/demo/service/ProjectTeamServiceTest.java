package com.example.demo.service;

import com.example.demo.model.Project;
import com.example.demo.model.ProjectMember;
import com.example.demo.model.TeamMember;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.TeamMemberRepository;
import com.example.demo.repository.TeamRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProjectTeamServiceTest {
    private final TeamRepository teams = mock(TeamRepository.class);
    private final TeamMemberRepository teamMembers = mock(TeamMemberRepository.class);
    private final ProjectMemberRepository projectMembers = mock(ProjectMemberRepository.class);
    private final ProjectTeamService service = new ProjectTeamService(teams, teamMembers, projectMembers);

    @Test
    void addsMissingMembersWithoutRemovingExistingOnes() {
        Project project = new Project();
        project.setId(1L);
        project.setTeamId(2L);
        ProjectMember existing = new ProjectMember();
        existing.setLogin("Alice");
        ProjectMember added = new ProjectMember();
        added.setLogin("Bob");
        when(teams.existsById(2L)).thenReturn(true);
        when(projectMembers.findByProjectId(1L)).thenReturn(List.of(existing, added));
        when(teamMembers.findByTeamIdAndLoginIgnoreCase(2L, "Alice")).thenReturn(Optional.of(new TeamMember()));
        service.syncMembers(project);
        var captor = org.mockito.ArgumentCaptor.forClass(TeamMember.class);
        verify(teamMembers).save(captor.capture());
        assertEquals(2L, captor.getValue().getTeamId());
        assertEquals("Bob", captor.getValue().getLogin());
        verify(teamMembers, never()).delete(any());
    }

    @Test
    void noTeamIsANoOpAndMissingTeamIsAnError() {
        Project project = new Project();
        project.setId(1L);
        service.syncMembers(project);
        verifyNoInteractions(teams, projectMembers, teamMembers);
        project.setTeamId(2L);
        assertThrows(ResponseStatusException.class, () -> service.syncMembers(project));
        verifyNoInteractions(projectMembers, teamMembers);
    }
}
