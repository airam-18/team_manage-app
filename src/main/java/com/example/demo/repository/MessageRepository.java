package com.example.demo.repository;

import com.example.demo.model.Message;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MessageRepository extends JpaRepository<Message, Long> {
    List<Message> findByRecipientLoginIgnoreCaseOrderByCreatedAtDesc(String recipientLogin);

    List<Message> findByProjectIdOrderByCreatedAtAsc(Long projectId);

    long countByRecipientLoginIgnoreCaseAndReadAtIsNull(String recipientLogin);

    List<Message> findBySenderLoginAndRecipientLoginOrSenderLoginAndRecipientLoginOrderByCreatedAtAsc(
            String s1, String r1, String s2, String r2);
}
