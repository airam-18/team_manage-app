package com.example.demo.controller;

import com.example.demo.model.ActivityEvent;
import com.example.demo.model.Project;
import com.example.demo.model.ProjectMember;
import com.example.demo.model.ReviewRecord;
import com.example.demo.model.Role;
import com.example.demo.model.User;
import com.example.demo.repository.ActivityEventRepository;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.ReviewRecordRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.ActivityService;
import com.example.demo.service.ProjectAccessService;
import com.example.demo.service.ProjectTeamService;
import com.example.demo.service.TeamAccessService;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    public record ProjectUpdate(String name, String description, Long teamId, LocalDate startDate, LocalDate dueDate) {}
    public record MemberRole(Role role) {}
    public record TeamAssignment(Long teamId) {}
    public record CreateProjectTeam(String name) {}
    public record AddMember(Long userId) {}

    private final ProjectRepository projects;
    private final ProjectMemberRepository members;
    private final ActivityEventRepository activity;
    private final ReviewRecordRepository reviews;
    private final ActivityService activityLog;
    private final ProjectAccessService access;
    private final ProjectTeamService projectTeams;
    private final UserRepository users;
    private final TeamAccessService teamAccess;

    public ProjectController(ProjectRepository projects, ProjectMemberRepository members,
                             ActivityEventRepository activity, ReviewRecordRepository reviews,
                             ActivityService activityLog, ProjectAccessService access, ProjectTeamService projectTeams,
                             UserRepository users, TeamAccessService teamAccess) {
        this.projects = projects;
        this.members = members;
        this.activity = activity;
        this.reviews = reviews;
        this.activityLog = activityLog;
        this.access = access;
        this.projectTeams = projectTeams;
        this.users = users;
        this.teamAccess = teamAccess;
    }

    private User current(OAuth2User principal) {
        return access.current(principal);
    }

    private Project requireVisible(Long id, User me) {
        return access.requireVisible(id, me);
    }

    /** Admins see every project; everyone else sees the projects they belong to. */
    @GetMapping
    public List<Project> list(@AuthenticationPrincipal OAuth2User principal) {
        User me = current(principal);
        if (me.getRole() == Role.ADMIN) return projects.findAll();
        List<Long> ids = members.findByLoginIgnoreCase(me.getLogin()).stream().map(ProjectMember::getProjectId).toList();
        return projects.findAllById(ids);
    }

    @PostMapping
    @Transactional
    public Project create(@AuthenticationPrincipal OAuth2User principal, @RequestBody Project body) {
        User me = current(principal);
        Project p = new Project();
        p.setName(body.getName());
        p.setDescription(body.getDescription());
        if (body.getTeamId() != null) {
            teamAccess.requireVisible(body.getTeamId(), me);
            projectTeams.requireTeam(body.getTeamId());
        }
        p.setTeamId(body.getTeamId());
        p.setStartDate(body.getStartDate());
        p.setDueDate(body.getDueDate());
        p.setOwnerLogin(me.getLogin());
        p = projects.save(p);

        ProjectMember owner = new ProjectMember();
        owner.setProjectId(p.getId());
        owner.setLogin(me.getLogin());
        owner.setAvatarUrl(me.getAvatarUrl());
        owner.setProjectRole(me.getRole());
        members.save(owner);
        projectTeams.syncMembers(p);

        activityLog.record(p.getId(), null, me.getLogin(), "PROJECT_CREATED", "Created project " + p.getName());
        return p;
    }

    @PutMapping("/{id}")
    @Transactional
    public Project update(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id,
                          @RequestBody ProjectUpdate req) {
        User me = current(principal);
        Project p = requireVisible(id, me);
        if (req.name() != null && !req.name().isBlank()) p.setName(req.name());
        p.setDescription(req.description());
        if (req.teamId() != null) {
            teamAccess.requireVisible(req.teamId(), me);
            projectTeams.requireTeam(req.teamId());
        }
        p.setTeamId(req.teamId());
        p.setStartDate(req.startDate());
        p.setDueDate(req.dueDate());
        activityLog.record(id, null, me.getLogin(), "PROJECT_UPDATED", "Updated project details");
        p = projects.save(p);
        projectTeams.syncMembers(p);
        return p;
    }

    @PutMapping("/{id}/team")
    @Transactional
    public Project assignTeam(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id,
                              @RequestBody TeamAssignment req) {
        User user = current(principal);
        Project project = requireVisible(id, user);
        if (req.teamId() != null) {
            teamAccess.requireVisible(req.teamId(), user);
            projectTeams.requireTeam(req.teamId());
        }
        project.setTeamId(req.teamId());
        project = projects.save(project);
        projectTeams.syncMembers(project);
        activityLog.record(id, null, user.getLogin(), "PROJECT_TEAM_CHANGED", "Updated project team");
        return project;
    }

    @PostMapping("/{id}/team")
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public Project createTeam(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id,
                              @RequestBody CreateProjectTeam req) {
        User user = current(principal);
        Project project = requireVisible(id, user);
        if (project.getTeamId() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Project already has a team");
        }
        project.setTeamId(projectTeams.createTeam(req.name(), project.getOwnerLogin()).getId());
        project = projects.save(project);
        projectTeams.syncMembers(project);
        activityLog.record(id, null, user.getLogin(), "PROJECT_TEAM_CHANGED", "Created project team " + req.name().trim());
        return project;
    }

    @PutMapping("/{id}/members/{login}/role")
    public ProjectMember setMemberRole(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id,
                                       @PathVariable String login, @RequestBody MemberRole req) {
        User me = current(principal);
        requireVisible(id, me);
        if (req.role() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "role required");
        ProjectMember m = members.findByProjectIdAndLoginIgnoreCase(id, login)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Not a project member"));
        m.setProjectRole(req.role());
        activityLog.record(id, null, me.getLogin(), "ROLE_CHANGED", login + " is now " + req.role() + " on this project");
        return members.save(m);
    }

    @GetMapping("/{id}/members")
    public List<ProjectMember> members(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id) {
        requireVisible(id, current(principal));
        return members.findByProjectId(id);
    }

    @PostMapping("/{id}/members")
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectMember addMember(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id,
                                   @RequestBody AddMember req) {
        User actor = current(principal);
        if (actor.getRole() != Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only administrators can add project members");
        }
        Project project = requireVisible(id, actor);
        if (req.userId() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "userId required");
        User user = users.findById(req.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "App user not found"));
        if (user.getLogin() == null || user.getLogin().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "App user has no GitHub login");
        }
        if (members.findByProjectIdAndLoginIgnoreCase(id, user.getLogin()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "User is already a project member");
        }
        ProjectMember member = new ProjectMember();
        member.setProjectId(id);
        member.setLogin(user.getLogin());
        member.setAvatarUrl(user.getAvatarUrl());
        member = members.save(member);
        projectTeams.syncMembers(project);
        activityLog.record(id, null, actor.getLogin(), "MEMBER_ADDED", "Added " + user.getLogin() + " to the project");
        return member;
    }

    @GetMapping("/{id}/activity")
    public List<ActivityEvent> activity(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id,
                                        @RequestParam(defaultValue = "50") int limit) {
        requireVisible(id, current(principal));
        return activity.findByProjectIdOrderByCreatedAtDesc(id, PageRequest.of(0, Math.max(1, Math.min(limit, 200))));
    }

    @GetMapping("/{id}/reviews")
    public List<ReviewRecord> reviews(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id) {
        requireVisible(id, current(principal));
        return reviews.findByProjectIdOrderByRequestedAtDesc(id);
    }
}
