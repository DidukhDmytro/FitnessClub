package com.example.fitnessclub.web.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record TrainerWorkloadRowDto(
        UUID trainerId,
        String trainerName,
        long sessionsTotal,
        long scheduled,
        long completed,
        long cancelled,
        long totalEnrolled,
        BigDecimal averageFillRate
) {
}
