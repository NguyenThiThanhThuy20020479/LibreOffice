package com.example.demo.repository;

import com.example.demo.model.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProjectRepository extends JpaRepository<Project, Long> {
    List<Project> findByOwnerId(Long ownerId);

    @Query("SELECT p FROM Project p WHERE p.id IN " +
           "(SELECT pm.id.projectId FROM ProjectMember pm WHERE pm.id.userId = :userId)")
    List<Project> findByMemberUserId(@Param("userId") Long userId);
}
