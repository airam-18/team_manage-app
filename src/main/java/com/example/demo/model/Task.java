package com.example.demo.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;

@Entity
@Table(name = "tasks")
@Data

public class Task{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    private String title;
    private String status;
    private String priority;
    private LocalDate deadline;
    private String pullRequestUrl;
    private boolean reviewRequested;
    private String reviewer;
    private String reviewState;
        private LocalDate lastReminderOn;
    @Column(length = 512)
    private String lastDeadlineNotice;
    private Long projectId;
    private Integer githubNumber;
    private String kind;
    private String assigneeLogin;
    private String githubUrl;
}
