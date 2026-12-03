package com.example.demo.controller;

import com.example.demo.model.Team;
import com.example.demo.model.TeamMember;
import com.example.demo.model.User;
import com.example.demo.model.Role;
import com.example.demo.repository.TeamMemberRepository;
import com.example.demo.repository.TeamRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.service.ProjectAccessService;
import com.example.demo.service.TeamAccessService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Teams group people across projects. Writes are limited to admins and team leads in SecurityConfig. */
@RestController
@RequestMapping("/api/teams")
public class TeamController {

    public record TeamRequest(String name, String description, String leadLogin) {}
    public record MemberRequest(String login) {}
    public record TeamView(Long id, String name, String description, String leadLogin, List<String> members) {}

    private final TeamRepository teams;
    private final TeamMemberRepository teamMembers;
    private final ProjectRepository projects;
    private final ProjectAccessService access;
    private final TeamAccessService teamAccess;

    public TeamController(TeamRepository teams, TeamMemberRepository teamMembers, ProjectRepository projects,
                          ProjectAccessService access, TeamAccessService teamAccess) {
        this.teams = teams;
        this.teamMembers = teamMembers;
        this.projects = projects;
        this.access = access;
        this.teamAccess = teamAccess;
    }

    private TeamView view(Team t) {
        return new TeamView(t.getId(), t.getName(), t.getDescription(), t.getLeadLogin(),
                teamMembers.findByTeamId(t.getId()).stream().map(TeamMember::getLogin).toList());
    }

    private Team find(Long id) {
        return teams.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping
    public List<TeamView> list(@AuthenticationPrincipal OAuth2User principal) {
        User user = access.current(principal);
        List<Team> visible = user.getRole() == Role.ADMIN
                ? teams.findAll() : teams.findAllById(teamAccess.visibleTeamIds(user));
        return visible.stream().map(this::view).toList();
    }

    @PostMapping
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public TeamView create(@AuthenticationPrincipal OAuth2User principal, @RequestBody TeamRequest req) {
        User user = access.current(principal);
        if (req.name() == null || req.name().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "name required");
        }
        Team t = new Team();
        t.setName(req.name().trim());
        t.setDescription(req.description());
        t.setLeadLogin(req.leadLogin());
        t = teams.save(t);
        if (user.getRole() != Role.ADMIN) addMember(t.getId(), user.getLogin());
        if (req.leadLogin() != null && !req.leadLogin().isBlank()) addMember(t.getId(), req.leadLogin());
        return view(t);
    }

    @PutMapping("/{id}")
    public TeamView update(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id, @RequestBody TeamRequest req) {
        teamAccess.requireVisible(id, access.current(principal));
        Team t = find(id);
        if (req.name() != null && !req.name().isBlank()) t.setName(req.name().trim());
        t.setDescription(req.description());
        t.setLeadLogin(req.leadLogin());
        return view(teams.save(t));
    }

    @PostMapping("/{id}/members")
    public TeamView addMember(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id, @RequestBody MemberRequest req) {
        teamAccess.requireVisible(id, access.current(principal));
        return view(addMember(id, req.login()));
    }

    private Team addMember(Long id, String login) {
        Team t = find(id);
        if (login == null || login.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "login required");
        login = login.trim();
        if (teamMembers.findByTeamIdAndLoginIgnoreCase(id, login).isEmpty()) {
            TeamMember m = new TeamMember();
            m.setTeamId(id);
            m.setLogin(login);
            teamMembers.save(m);
        }
        return t;
    }

    @DeleteMapping("/{id}/members/{login}")
    public TeamView removeMember(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id, @PathVariable String login) {
        teamAccess.requireVisible(id, access.current(principal));
        Team t = find(id);
        teamMembers.findByTeamIdAndLogin(id, login).ifPresent(teamMembers::delete);
        return view(t);
    }

    @DeleteMapping("/{id}")
    @Transactional
    public void delete(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id) {
        teamAccess.requireVisible(id, access.current(principal));
        Team t = find(id);
        if (projects.existsByTeamId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Unlink this team from its projects before deleting it");
        }
        teamMembers.deleteByTeamId(id);
        teams.delete(t);
    }
}
