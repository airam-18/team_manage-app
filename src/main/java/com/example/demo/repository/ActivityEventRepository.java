package com.example.demo.repository;

import com.example.demo.model.ActivityEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ActivityEventRepository extends JpaRepository<ActivityEvent, Long> {
    List<ActivityEvent> findByProjectIdOrderByCreatedAtDesc(Long projectId, Pageable page);
}
