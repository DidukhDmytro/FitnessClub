package com.example.fitnessclub.web.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.fitnessclub.exception.ApiMessages;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ClassSessionCreateRequestDto(
        @NotBlank(message = ApiMessages.SESSION_NAME_REQUIRED)
        @Size(max = ApiLimits.SESSION_NAME_MAX_LENGTH, message = ApiMessages.SESSION_NAME_TOO_LONG)
        String name,
        @NotNull(message = ApiMessages.SESSION_TRAINER_REQUIRED)
        UUID trainerId,
        @NotNull(message = ApiMessages.SESSION_START_REQUIRED)
        @Future(message = ApiMessages.SESSION_START_FUTURE)
        Instant startTime,
        @Min(value = ApiLimits.MIN_SESSION_DURATION_MINUTES, message = ApiMessages.SESSION_DURATION_MIN)
        @Max(value = ApiLimits.MAX_SESSION_DURATION_MINUTES, message = ApiMessages.SESSION_DURATION_MAX)
        int durationMinutes,
        @Min(value = ApiLimits.MIN_SESSION_CAPACITY, message = ApiMessages.SESSION_CAPACITY_MIN)
        int capacity
) {
}
