package com.example.fitnessclub.web.dto;

import java.util.UUID;

import com.example.fitnessclub.exception.ApiMessages;
import jakarta.validation.constraints.NotNull;

public record EnrollmentRequestDto(
        @NotNull(message = ApiMessages.MEMBER_ID_REQUIRED)
        UUID memberId
) {
}
