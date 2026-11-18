package com.example.demo.repository;

import com.example.demo.model.Message;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MessageRepository extends JpaRepository<Message, Long> {
    List<Message> findByRecipientLoginOrderByCreatedAtDesc(String recipientLogin);

    List<Message> findByProjectIdOrderByCreatedAtAsc(Long projectId);

    long countByRecipientLoginAndReadAtIsNull(String recipientLogin);

    List<Message> findBySenderLoginAndRecipientLoginOrSenderLoginAndRecipientLoginOrderByCreatedAtAsc(
            String s1, String r1, String s2, String r2);
}
