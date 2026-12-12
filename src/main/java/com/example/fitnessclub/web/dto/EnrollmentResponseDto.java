package com.example.fitnessclub.web.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.fitnessclub.domain.enumerate.EnrollmentStatus;

public record EnrollmentResponseDto(
        UUID id,
        UUID sessionId,
        UUID memberId,
        EnrollmentStatus status,
        Instant enrolledAt
) {
}
