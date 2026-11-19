package com.example.demo.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.Instant;

/** One entry in a project's activity feed. */
@Entity
@Table(name = "activity_events", indexes = @Index(columnList = "projectId, createdAt"))
@Data
public class ActivityEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long projectId;
    private Long taskId;
    private String actor;
    private String type;

    @Column(length = 1000)
    private String summary;

    private Instant createdAt = Instant.now();
}
