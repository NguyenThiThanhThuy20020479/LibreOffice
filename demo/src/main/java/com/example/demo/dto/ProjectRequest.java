package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProjectRequest {

    @NotBlank(message = "{project.name.notBlank}")
    @Size(max = 150, message = "{project.name.size}")
    private String name;

    private String description;
}
