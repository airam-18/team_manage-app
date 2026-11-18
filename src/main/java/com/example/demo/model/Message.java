package com.example.demo.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.Instant;

@Entity
@Table(name = "messages")
@Data
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String senderLogin;

    // Exactly one of recipientLogin (direct) or projectId (channel) is set.
    private String recipientLogin;
    private Long projectId;

    @Column(length = 4000)
    private String body;

    private Instant createdAt = Instant.now();
    private Instant readAt;
}
