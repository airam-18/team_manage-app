package com.example.demo.repository;

import com.example.demo.model.ReviewRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReviewRecordRepository extends JpaRepository<ReviewRecord, Long> {
    List<ReviewRecord> findByProjectIdOrderByRequestedAtDesc(Long projectId);
    List<ReviewRecord> findByTaskIdOrderByRequestedAtDesc(Long taskId);
    Optional<ReviewRecord> findFirstByTaskIdAndStateOrderByRequestedAtDesc(Long taskId, String state);
}
