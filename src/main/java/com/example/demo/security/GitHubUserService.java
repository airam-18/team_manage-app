package com.example.demo.security;

import com.example.demo.model.User;
import com.example.demo.repository.UserRepository;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;

/** Loads the GitHub profile and creates or updates the matching local user. The first user becomes ADMIN. */
@Service
public class GitHubUserService extends DefaultOAuth2UserService {

    private final UserRepository users;
    private final GitHubSignInPolicy signInPolicy;

    public GitHubUserService(UserRepository users, GitHubSignInPolicy signInPolicy) {
        this.users = users;
        this.signInPolicy = signInPolicy;
    }

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest request) {
        OAuth2User gh = super.loadUser(request);
        Long githubId = ((Number) gh.getAttributes().get("id")).longValue();
        signInPolicy.requireAllowed(githubId);

        User user = users.findByGithubId(githubId).orElseGet(() -> {
            User u = new User();
            u.setGithubId(githubId);
            u.setRole(signInPolicy.roleForNewUser(githubId, users.count() == 0));
            return u;
        });
        user.setLogin((String) gh.getAttributes().get("login"));
        user.setName((String) gh.getAttributes().get("name"));
        user.setEmail((String) gh.getAttributes().get("email"));
        user.setAvatarUrl((String) gh.getAttributes().get("avatar_url"));
        user.setGithubToken(request.getAccessToken().getTokenValue());
        users.save(user);

        Map<String, Object> attrs = new HashMap<>(gh.getAttributes());
        attrs.put("appUserId", user.getId());
        return new DefaultOAuth2User(
                AuthorityUtils.createAuthorityList("ROLE_" + user.getRole().name()), attrs, "login");
    }
}
