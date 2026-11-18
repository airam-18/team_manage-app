package com.example.demo.controller;

import com.example.demo.model.Message;
import com.example.demo.model.User;
import com.example.demo.repository.MessageRepository;
import com.example.demo.repository.ProjectMemberRepository;
import com.example.demo.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class MessageController {

    public record SendRequest(String recipientLogin, Long projectId, String body) {}

    private static final int MAX_LENGTH = 4000;

    private final MessageRepository messages;
    private final UserRepository users;
    private final ProjectMemberRepository members;

    public MessageController(MessageRepository messages, UserRepository users, ProjectMemberRepository members) {
        this.messages = messages;
        this.users = users;
        this.members = members;
    }

    private String login(OAuth2User principal) {
        Long id = ((Number) principal.getAttribute("appUserId")).longValue();
        return users.findById(id).map(User::getLogin)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    private boolean isMember(Long projectId, String login) {
        return members.findByProjectIdAndLogin(projectId, login).isPresent();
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
            if (users.findAll().stream().noneMatch(u -> req.recipientLogin().equalsIgnoreCase(u.getLogin()))) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "unknown recipient");
            }
            m.setRecipientLogin(req.recipientLogin());
        } else {
            if (!isMember(req.projectId(), me)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "not a project member");
            }
            m.setProjectId(req.projectId());
        }
        return messages.save(m);
    }

    @GetMapping("/messages/inbox")
    public List<Message> inbox(@AuthenticationPrincipal OAuth2User principal) {
        return messages.findByRecipientLoginOrderByCreatedAtDesc(login(principal));
    }

    @GetMapping("/messages/unread-count")
    public Map<String, Long> unread(@AuthenticationPrincipal OAuth2User principal) {
        return Map.of("unread", messages.countByRecipientLoginAndReadAtIsNull(login(principal)));
    }

    @GetMapping("/messages/with/{other}")
    public List<Message> conversation(@AuthenticationPrincipal OAuth2User principal, @PathVariable String other) {
        String me = login(principal);
        return messages.findBySenderLoginAndRecipientLoginOrSenderLoginAndRecipientLoginOrderByCreatedAtAsc(
                me, other, other, me);
    }

    @PostMapping("/messages/{id}/read")
    public Message markRead(@AuthenticationPrincipal OAuth2User principal, @PathVariable Long id) {
        Message m = messages.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!login(principal).equals(m.getRecipientLogin())) {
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
