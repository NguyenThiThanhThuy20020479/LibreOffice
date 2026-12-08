package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LoginRequest {

    @NotBlank(message = "{login.username.notBlank}")
    private String username;

    @NotBlank(message = "{login.password.notBlank}")
    private String password;
}
