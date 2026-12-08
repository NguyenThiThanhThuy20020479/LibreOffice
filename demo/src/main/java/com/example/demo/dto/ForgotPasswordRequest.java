package com.example.demo.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ForgotPasswordRequest {

    @NotBlank(message = "{forgotPassword.email.notBlank}")
    @Email(message = "{forgotPassword.email.invalid}")
    private String email;
}
