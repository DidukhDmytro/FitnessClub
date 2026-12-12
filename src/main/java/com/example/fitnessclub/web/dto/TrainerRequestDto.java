package com.example.fitnessclub.web.dto;

import com.example.fitnessclub.exception.ApiMessages;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TrainerRequestDto(
        @NotBlank(message = ApiMessages.FULL_NAME_REQUIRED)
        @Size(max = ApiLimits.FULL_NAME_MAX_LENGTH, message = ApiMessages.FULL_NAME_TOO_LONG)
        String fullName,
        @NotBlank(message = ApiMessages.EMAIL_REQUIRED)
        @Email(message = ApiMessages.EMAIL_INVALID)
        @Size(max = ApiLimits.EMAIL_MAX_LENGTH, message = ApiMessages.EMAIL_TOO_LONG)
        String email,
        @Size(max = ApiLimits.SPECIALIZATION_MAX_LENGTH, message = ApiMessages.SPECIALIZATION_TOO_LONG)
        String specialization
) {
}
