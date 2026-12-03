package com.example.demo.repository;

import com.example.demo.model.ProjectMember;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, Long> {
    List<ProjectMember> findByProjectId(Long projectId);
    List<ProjectMember> findByLogin(String login);
    List<ProjectMember> findByLoginIgnoreCase(String login);
    List<ProjectMember> findByProjectIdIn(Collection<Long> projectIds);
    Optional<ProjectMember> findByProjectIdAndLogin(Long projectId, String login);
    Optional<ProjectMember> findByProjectIdAndLoginIgnoreCase(Long projectId, String login);
}
