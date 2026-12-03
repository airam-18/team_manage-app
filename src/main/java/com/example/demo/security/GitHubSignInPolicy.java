package com.example.demo.security;

import com.example.demo.model.Role;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.stereotype.Component;

@Component
public class GitHubSignInPolicy {
    private final boolean restricted;
    private final boolean requireInitialAdmin;
    private final Long initialAdminId;
    private final Set<Long> allowedIds;

    public GitHubSignInPolicy(@Value("${app.github.restrict-sign-in:false}") boolean restricted,
                              @Value("${app.github.require-initial-admin:false}") boolean requireInitialAdmin,
                              @Value("${app.github.initial-admin-id:}") String initialAdminId,
                              @Value("${app.github.allowed-ids:}") String allowedIds) {
        this.restricted = restricted;
        this.requireInitialAdmin = requireInitialAdmin || restricted;
        this.initialAdminId = initialAdminId.isBlank() ? null : parseId(initialAdminId.trim());
        this.allowedIds = Arrays.stream(allowedIds.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .map(GitHubSignInPolicy::parseId)
                .collect(Collectors.toUnmodifiableSet());
        if (this.requireInitialAdmin && this.initialAdminId == null) {
            throw new IllegalStateException("APP_GITHUB_INITIAL_ADMIN_ID is required when an initial administrator is required");
        }
    }

    private static long parseId(String value) {
        try {
            long id = Long.parseLong(value);
            if (id > 0) return id;
        } catch (NumberFormatException ignored) {
            // Report the same configuration error for all invalid IDs.
        }
        throw new IllegalStateException("GitHub account IDs must be positive integers");
    }

    public void requireAllowed(long githubId) {
        if (restricted && !Long.valueOf(githubId).equals(initialAdminId) && !allowedIds.contains(githubId)) {
            throw denied("This GitHub account is not approved to access the workspace");
        }
    }

    public Role roleForNewUser(long githubId, boolean firstUser) {
        if (firstUser && requireInitialAdmin && !Long.valueOf(githubId).equals(initialAdminId)) {
            throw denied("The configured administrator must sign in first");
        }
        return firstUser ? Role.ADMIN : Role.DEVELOPER;
    }

    private static OAuth2AuthenticationException denied(String description) {
        return new OAuth2AuthenticationException(new OAuth2Error("access_denied", description, null));
    }
}
