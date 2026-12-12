package com.example.fitnessclub.service;

import java.math.BigDecimal;
import java.util.UUID;

public record TrainerWorkloadRow(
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
