package com.example.fitnessclub.web.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.fitnessclub.domain.enumerate.SessionStatus;

public record ClassSessionResponseDto(
        UUID id,
        String name,
        UUID trainerId,
        Instant startTime,
        int durationMinutes,
        Instant endTime,
        int capacity,
        SessionStatus status,
        long version
) {
}
