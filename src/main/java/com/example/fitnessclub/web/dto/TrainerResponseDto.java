package com.example.fitnessclub.web.dto;

import java.util.UUID;

public record TrainerResponseDto(
        UUID id,
        String fullName,
        String email,
        String specialization,
        long version
) {
}
