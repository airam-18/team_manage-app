package com.example.demo.model;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "project_members", uniqueConstraints = @UniqueConstraint(columnNames = {"projectId", "login"}))
@Data
public class ProjectMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long projectId;
    private String login;
    private String avatarUrl;

    @Enumerated(EnumType.STRING)
    private Role projectRole = Role.DEVELOPER;
}
