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
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    public record ProjectUpdate(String name, String description, Long teamId, LocalDate startDate, LocalDate dueDate) {}
    public record MemberRole(Role role) {}

    private final ProjectRepository projects;
    private final ProjectMemberRepository members;
    private final UserRepository users;
    private final ActivityEventRepository activity;
    private final ReviewRecordRepository reviews;
    private final ActivityService activityLog;

    public ProjectController(ProjectRepository projects, ProjectMemberRepository members, UserRepository users,
                             ActivityEventRepository activity, ReviewRecordRepository reviews,
                             ActivityService activityLog) {
        this.projects = projects;
        this.members = members;
        this.users = users;
        this.activity = activity;
        this.reviews = reviews;
        this.activityLog = activityLog;
    }

    private User current(OAuth2User principal) {
        Long id = ((Number) principal.getAttribute("appUserId")).longValue();
        return users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    private Project requireVisible(Long id, User me) {
        Project p = projects.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (me.getRole() != Role.ADMIN && members.findByProjectIdAndLogin(id, me.getLogin()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not a project member");
        }
        return p;
    }

    /** Admins see every project; everyone else sees the projects they belong to. */
    @GetMapping
    public List<Project> list(@AuthenticationPrincipal OAuth2User principal) {
        User me = current(principal);
        if (me.getRole() == Role.ADMIN) return projects.findAll();
        List<Long> ids = members.findByLogin(me.getLogin()).stream().map(ProjectMember::getProjectId).toList();
        return projects.findAllById(ids);
    }

    @PostMapping
    public Project create(@AuthenticationPrincipal OAuth2User principal, @RequestBody Project body) {
        User me = current(principal);
        Project p = new Project();
        p.setName(body.getName());
        p.setDescription(body.getDescription());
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

        activityLog.record(p.getId(), null, me.getLogin(), "PROJECT_CREATED", "Created project " + p.getName());
        return p;
    }

    @PutMapping("/{id}")
    public Project update(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id,
                          @RequestBody ProjectUpdate req) {
        User me = current(principal);
        Project p = requireVisible(id, me);
        if (req.name() != null && !req.name().isBlank()) p.setName(req.name());
        p.setDescription(req.description());
        p.setTeamId(req.teamId());
        p.setStartDate(req.startDate());
        p.setDueDate(req.dueDate());
        activityLog.record(id, null, me.getLogin(), "PROJECT_UPDATED", "Updated project details");
        return projects.save(p);
    }

    @PutMapping("/{id}/members/{login}/role")
    public ProjectMember setMemberRole(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id,
                                       @PathVariable String login, @RequestBody MemberRole req) {
        User me = current(principal);
        requireVisible(id, me);
        if (req.role() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "role required");
        ProjectMember m = members.findByProjectIdAndLogin(id, login)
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
