package com.example.demo.service;

import com.example.demo.model.Project;
import com.example.demo.model.ProjectMember;
import com.example.demo.model.Team;
import com.example.demo.model.TeamMember;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.TeamMemberRepository;
import com.example.demo.repository.TeamRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProjectTeamService {
    private final TeamRepository teams;
    private final TeamMemberRepository teamMembers;
    private final ProjectMemberRepository projectMembers;

    public ProjectTeamService(TeamRepository teams, TeamMemberRepository teamMembers,
                              ProjectMemberRepository projectMembers) {
        this.teams = teams;
        this.teamMembers = teamMembers;
        this.projectMembers = projectMembers;
    }

    @Transactional
    public void syncMembers(Project project) {
        Long teamId = project.getTeamId();
        if (teamId == null) return;
        if (!teams.existsById(teamId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The project's team no longer exists");
        }
        for (ProjectMember member : projectMembers.findByProjectId(project.getId())) {
            String login = member.getLogin();
            if (login != null && !login.isBlank()
                    && teamMembers.findByTeamIdAndLoginIgnoreCase(teamId, login).isEmpty()) {
                TeamMember teamMember = new TeamMember();
                teamMember.setTeamId(teamId);
                teamMember.setLogin(login);
                teamMembers.save(teamMember);
            }
        }
    }

    public Team requireTeam(Long id) {
        return teams.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "Team not found"));
    }

    public Team createTeam(String name, String leadLogin) {
        if (name == null || name.isBlank() || name.trim().length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Team name must be 1 to 255 characters");
        }
        Team team = new Team();
        team.setName(name.trim());
        team.setLeadLogin(leadLogin);
        return teams.save(team);
    }
}
