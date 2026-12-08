package com.example.demo.service;

import com.example.demo.dto.ProjectRequest;
import com.example.demo.dto.ProjectResponse;
import com.example.demo.model.LoginUser;
import com.example.demo.model.Project;
import com.example.demo.repository.LoginUserRepository;
import com.example.demo.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final LoginUserRepository loginUserRepository;

    public List<ProjectResponse> getAll() {
        return projectRepository.findAll().stream()
                .map(ProjectResponse::from)
                .toList();
    }

    public List<ProjectResponse> getMyProjects(String username) {
        LoginUser user = loginUserRepository.findByUsername(username)
                .orElseThrow(() -> new NoSuchElementException("User not found: " + username));

        if ("ADMIN".equals(user.getRole())) {
            return getAll();
        }

        return projectRepository.findByMemberUserId(user.getId()).stream()
                .map(ProjectResponse::from)
                .toList();
    }

    public ProjectResponse getById(Long id) {
        Project project = projectRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Project not found: " + id));
        return ProjectResponse.from(project);
    }

    public ProjectResponse create(ProjectRequest request, String username) {
        LoginUser owner = loginUserRepository.findByUsername(username)
                .orElseThrow(() -> new NoSuchElementException("User not found: " + username));

        Project project = new Project();
        project.setName(request.getName());
        project.setDescription(request.getDescription());
        project.setOwner(owner);

        return ProjectResponse.from(projectRepository.save(project));
    }

    public ProjectResponse update(Long id, ProjectRequest request, String username) {
        Project project = projectRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Project not found: " + id));

        checkOwnerOrAdmin(project, username);

        project.setName(request.getName());
        project.setDescription(request.getDescription());

        return ProjectResponse.from(projectRepository.save(project));
    }

    public void delete(Long id, String username) {
        Project project = projectRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Project not found: " + id));

        checkOwnerOrAdmin(project, username);

        projectRepository.deleteById(id);
    }

    private void checkOwnerOrAdmin(Project project, String username) {
        LoginUser requester = loginUserRepository.findByUsername(username)
                .orElseThrow(() -> new NoSuchElementException("User not found: " + username));

        boolean isOwner = project.getOwner().getId().equals(requester.getId());
        boolean isAdmin = "ADMIN".equals(requester.getRole());

        if (!isOwner && !isAdmin) {
            throw new AccessDeniedException("You do not have permission to modify this project");
        }
    }
}
