package com.example.demo.controller;

import com.example.demo.model.Role;
import com.example.demo.model.User;
import com.example.demo.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api")
public class UserController {

    public record UserView(Long id, String login, String name, String email, String avatarUrl, Role role) {
        static UserView of(User u) {
            return new UserView(u.getId(), u.getLogin(), u.getName(), u.getEmail(), u.getAvatarUrl(), u.getRole());
        }
    }

    public record RoleRequest(Role role) {}

    private final UserRepository users;

    public UserController(UserRepository users) {
        this.users = users;
    }

    @GetMapping("/me")
    public UserView me(@AuthenticationPrincipal OAuth2User principal) {
        Long id = ((Number) principal.getAttribute("appUserId")).longValue();
        return UserView.of(users.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.UNAUTHORIZED)));
    }

    @GetMapping("/users")
    public List<UserView> all() {
        return users.findAll().stream().map(UserView::of).toList();
    }

    @PutMapping("/users/{id}/role")
    public UserView setRole(@PathVariable Long id, @RequestBody RoleRequest req) {
        if (req.role() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "role required");
        }
        User u = users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        u.setRole(req.role());
        return UserView.of(users.save(u));
    }
}
