package com.example.demo.controller;

import com.example.demo.model.Message;
import com.example.demo.model.User;
import com.example.demo.repository.MessageRepository;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.repository.TeamMemberRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@RestController
@RequestMapping("/api")
public class MessageController {

    public record SendRequest(String recipientLogin, Long projectId, String body) {}
    public record Contact(String login, String name, boolean registered) {}

    private static final int MAX_LENGTH = 4000;

    private final MessageRepository messages;
    private final UserRepository users;
    private final ProjectMemberRepository members;
    private final TeamMemberRepository teamMembers;

    public MessageController(MessageRepository messages, UserRepository users, ProjectMemberRepository members,
                             TeamMemberRepository teamMembers) {
        this.messages = messages;
        this.users = users;
        this.members = members;
        this.teamMembers = teamMembers;
    }

    private String login(OAuth2User principal) {
        Long id = ((Number) principal.getAttribute("appUserId")).longValue();
        return users.findById(id).map(User::getLogin)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    private boolean isMember(Long projectId, String login) {
        return members.findByProjectIdAndLoginIgnoreCase(projectId, login).isPresent();
    }

    @PostMapping("/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public Message send(@AuthenticationPrincipal OAuth2User principal, @RequestBody SendRequest req) {
        String me = login(principal);
        if (req.body() == null || req.body().isBlank() || req.body().length() > MAX_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "body must be 1-" + MAX_LENGTH + " characters");
        }
        boolean direct = req.recipientLogin() != null && !req.recipientLogin().isBlank();
        boolean channel = req.projectId() != null;
        if (direct == channel) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "set exactly one of recipientLogin or projectId");
        }
        Message m = new Message();
        m.setSenderLogin(me);
        m.setBody(req.body().trim());
        if (direct) {
            User recipient = users.findByLoginIgnoreCase(req.recipientLogin().trim())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown recipient; they must sign in to the app first"));
            if (!sharesMembership(me, recipient.getLogin())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Direct messages require a shared team or project");
            }
            m.setRecipientLogin(recipient.getLogin());
        } else {
            if (!isMember(req.projectId(), me)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "not a project member");
            }
            m.setProjectId(req.projectId());
        }

        return messages.save(m);
    }

    private boolean sharesMembership(String first, String second) {
        var teamIds = teamMembers.findByLoginIgnoreCase(first).stream()
                .map(m -> m.getTeamId()).collect(java.util.stream.Collectors.toSet());
        if (teamMembers.findByLoginIgnoreCase(second).stream().anyMatch(m -> teamIds.contains(m.getTeamId()))) {
            return true;
        }
        var projectIds = members.findByLoginIgnoreCase(first).stream()
                .map(m -> m.getProjectId()).collect(java.util.stream.Collectors.toSet());
        return members.findByLoginIgnoreCase(second).stream().anyMatch(m -> projectIds.contains(m.getProjectId()));
    }

    @GetMapping("/messages/contacts")
    public List<Contact> contacts(@AuthenticationPrincipal OAuth2User principal) {
        String me = login(principal);
        var teamIds = teamMembers.findByLoginIgnoreCase(me).stream().map(m -> m.getTeamId()).distinct().toList();
        var projectIds = members.findByLoginIgnoreCase(me).stream().map(m -> m.getProjectId()).distinct().toList();
        Map<String, Contact> contacts = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (!teamIds.isEmpty()) {
            teamMembers.findByTeamIdIn(teamIds).forEach(member -> addContact(contacts, me, member.getLogin()));
        }
        if (!projectIds.isEmpty()) {
            members.findByProjectIdIn(projectIds).forEach(member -> addContact(contacts, me, member.getLogin()));
        }
        return List.copyOf(contacts.values());
    }

    private void addContact(Map<String, Contact> contacts, String me, String login) {
        if (login == null || login.isBlank() || login.equalsIgnoreCase(me) || contacts.containsKey(login)) return;
        User user = users.findByLoginIgnoreCase(login).orElse(null);
        Contact contact = user == null ? new Contact(login, null, false) : new Contact(user.getLogin(), user.getName(), true);
        contacts.put(login, contact);
    }

    @GetMapping("/messages/inbox")
    public List<Message> inbox(@AuthenticationPrincipal OAuth2User principal) {
        return messages.findByRecipientLoginIgnoreCaseOrderByCreatedAtDesc(login(principal));
    }

    @GetMapping("/messages/unread-count")
    public Map<String, Long> unread(@AuthenticationPrincipal OAuth2User principal) {
        return Map.of("unread", messages.countByRecipientLoginIgnoreCaseAndReadAtIsNull(login(principal)));
    }

    @GetMapping("/messages/with/{other}")
    public List<Message> conversation(@AuthenticationPrincipal OAuth2User principal, @PathVariable String other) {
        String me = login(principal);
        other = users.findByLoginIgnoreCase(other).map(User::getLogin).orElse(other);
        return messages.findBySenderLoginAndRecipientLoginOrSenderLoginAndRecipientLoginOrderByCreatedAtAsc(
                me, other, other, me);
    }

    @PostMapping("/messages/{id}/read")
    public Message markRead(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id) {
        Message m = messages.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!login(principal).equalsIgnoreCase(m.getRecipientLogin())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (m.getReadAt() == null) {
            m.setReadAt(Instant.now());
            messages.save(m);
        }
        return m;
    }

    @GetMapping("/projects/{projectId}/messages")
    public List<Message> channel(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long projectId) {
        if (!isMember(projectId, login(principal))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "not a project member");
        }
        return messages.findByProjectIdOrderByCreatedAtAsc(projectId);
    }
}
