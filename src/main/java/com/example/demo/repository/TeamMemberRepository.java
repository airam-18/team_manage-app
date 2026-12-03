package com.example.demo.repository;

import com.example.demo.model.TeamMember;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TeamMemberRepository extends JpaRepository<TeamMember, Long> {
    List<TeamMember> findByTeamId(Long teamId);
    List<TeamMember> findByLoginIgnoreCase(String login);
    List<TeamMember> findByTeamIdIn(Collection<Long> teamIds);
    Optional<TeamMember> findByTeamIdAndLogin(Long teamId, String login);
    Optional<TeamMember> findByTeamIdAndLoginIgnoreCase(Long teamId, String login);
    void deleteByTeamId(Long teamId);
}
