package com.example.demo.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "users")
@Data
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true)
    private Long githubId;

    private String login;
    private String name;
    private String email;
    private String avatarUrl;

    @Enumerated(EnumType.STRING)
    private Role role = Role.DEVELOPER;

    @JsonIgnore
    private String githubToken;
}
