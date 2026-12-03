package com.example.demo.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, GitHubUserService userService,
                                    @Value("${app.frontend-url}") String frontendUrl) throws Exception {
        http
            .csrf(csrf -> csrf
                .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                .ignoringRequestMatchers("/api/webhooks/**"))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/webhooks/**", "/api/csrf").permitAll()
                .requestMatchers("/api/users/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/github/projects/*/invitations").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/github/projects/*/collaborators").hasAnyRole("ADMIN", "TEAM_LEAD")
                .requestMatchers(HttpMethod.POST, "/api/projects/*/members").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/projects", "/api/projects/*/github/connect", "/api/projects/*/team",
                        "/api/github/projects/*/import", "/api/teams/**").hasAnyRole("ADMIN", "TEAM_LEAD")
                .requestMatchers(HttpMethod.PUT, "/api/projects/*/tasks/*").authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/projects/**", "/api/teams/**").hasAnyRole("ADMIN", "TEAM_LEAD")
                .requestMatchers(HttpMethod.DELETE, "/api/teams/**").hasAnyRole("ADMIN", "TEAM_LEAD")
                .requestMatchers("/api/**").authenticated()
                .anyRequest().permitAll())
            .oauth2Login(o -> o
                .userInfoEndpoint(u -> u.userService(userService))
                .defaultSuccessUrl(frontendUrl, true))
            .logout(l -> l.logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler()))
            .exceptionHandling(e -> e.defaultAuthenticationEntryPointFor(
                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                request -> request.getRequestURI().startsWith("/api/")));
        return http.build();
    }
}
