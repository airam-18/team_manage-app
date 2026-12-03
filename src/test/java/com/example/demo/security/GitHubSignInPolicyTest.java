package com.example.demo.security;

import com.example.demo.model.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GitHubSignInPolicyTest {
    @Test
    void onlyApprovedAccountsCanSignInAndAdminMustBeFirst() {
        GitHubSignInPolicy policy = new GitHubSignInPolicy(true, false, "123", "456, 789");
        assertDoesNotThrow(() -> policy.requireAllowed(123));
        assertDoesNotThrow(() -> policy.requireAllowed(456));
        assertThrows(OAuth2AuthenticationException.class, () -> policy.requireAllowed(999));
        assertThrows(OAuth2AuthenticationException.class, () -> policy.roleForNewUser(456, true));
        assertEquals(Role.ADMIN, policy.roleForNewUser(123, true));
        assertEquals(Role.DEVELOPER, policy.roleForNewUser(456, false));
    }

    @Test
    void restrictedModeFailsClosedForMissingOrInvalidConfiguration() {
        assertThrows(IllegalStateException.class, () -> new GitHubSignInPolicy(true, false, "", ""));
        assertThrows(IllegalStateException.class, () -> new GitHubSignInPolicy(false, true, "", ""));
        assertThrows(IllegalStateException.class, () -> new GitHubSignInPolicy(true, false, "not-a-number", ""));
        assertThrows(IllegalStateException.class, () -> new GitHubSignInPolicy(true, false, "123", "456,0"));
    }

    @Test
    void localModePreservesFirstUserBehavior() {
        GitHubSignInPolicy policy = new GitHubSignInPolicy(false, false, "", "");
        assertDoesNotThrow(() -> policy.requireAllowed(999));
        assertEquals(Role.ADMIN, policy.roleForNewUser(999, true));
        assertEquals(Role.DEVELOPER, policy.roleForNewUser(999, false));
    }

    @Test
    void openSignInStillRequiresConfiguredFirstAdministrator() {
        GitHubSignInPolicy policy = new GitHubSignInPolicy(false, true, "123", "");
        assertDoesNotThrow(() -> policy.requireAllowed(999));
        assertThrows(OAuth2AuthenticationException.class, () -> policy.roleForNewUser(999, true));
        assertEquals(Role.ADMIN, policy.roleForNewUser(123, true));
        assertEquals(Role.DEVELOPER, policy.roleForNewUser(999, false));
    }

    @Test
    void bindsRenderEnvironmentVariables() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                    "app.github.restrict-sign-in", "true")));
            context.getEnvironment().getPropertySources().addFirst(new SystemEnvironmentPropertySource("render-env",
                    Map.of("APP_GITHUB_INITIAL_ADMIN_ID", "123", "APP_GITHUB_ALLOWED_IDS", "456")));
            context.register(GitHubSignInPolicy.class);
            context.refresh();
            GitHubSignInPolicy policy = context.getBean(GitHubSignInPolicy.class);
            assertDoesNotThrow(() -> policy.requireAllowed(456));
            assertThrows(OAuth2AuthenticationException.class, () -> policy.requireAllowed(789));
            assertThrows(OAuth2AuthenticationException.class, () -> policy.roleForNewUser(456, true));
        }
    }

    @Test
    void bindsOpenSignInWithRequiredAdminFromEnvironment() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new SystemEnvironmentPropertySource("render-env",
                    Map.of("APP_GITHUB_RESTRICT_SIGN_IN", "false", "APP_GITHUB_REQUIRE_INITIAL_ADMIN", "true",
                            "APP_GITHUB_INITIAL_ADMIN_ID", "123")));
            context.register(GitHubSignInPolicy.class);
            context.refresh();
            GitHubSignInPolicy policy = context.getBean(GitHubSignInPolicy.class);
            assertDoesNotThrow(() -> policy.requireAllowed(789));
            assertThrows(OAuth2AuthenticationException.class, () -> policy.roleForNewUser(789, true));
            assertEquals(Role.DEVELOPER, policy.roleForNewUser(789, false));
        }
    }
}
