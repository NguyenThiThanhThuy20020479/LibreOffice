package com.example.demo.repository;

import com.example.demo.model.ProjectMember;
import com.example.demo.model.ProjectMemberId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, ProjectMemberId> {
    List<ProjectMember> findByIdProjectId(Long projectId);
    List<ProjectMember> findByIdUserId(Long userId);
}
