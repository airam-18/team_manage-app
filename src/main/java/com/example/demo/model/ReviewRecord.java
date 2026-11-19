package com.example.demo.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.Instant;

/** History of a review: who asked whom, and how it ended. */
@Entity
@Table(name = "review_records")
@Data
public class ReviewRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long taskId;
    private Long projectId;
    private String requestedBy;
    private String reviewer;

    // PENDING, APPROVED, CHANGES_REQUESTED, COMMENTED
    private String state = "PENDING";

    @Column(length = 4000)
    private String comment;

    private Instant requestedAt = Instant.now();
    private Instant decidedAt;
}
