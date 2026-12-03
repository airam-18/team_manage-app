package com.example.demo.rmi;

import java.io.Serializable;
import java.time.LocalDate;

public record TaskData(long id, Long projectId, String title, String status, String kind,
                       String assigneeLogin, LocalDate deadline, String githubUrl,
                       Integer githubNumber, String reviewer, boolean overdue, String priority) implements Serializable {}
