package com.example.fitnessclub.web.dto;

import java.time.LocalDate;

import com.example.fitnessclub.exception.ApiMessages;
import jakarta.validation.constraints.NotNull;

public record TrainerWorkloadRequestDto(
        @NotNull(message = ApiMessages.REPORT_FROM_REQUIRED)
        LocalDate from,
        @NotNull(message = ApiMessages.REPORT_TO_REQUIRED)
        LocalDate to
) {
}
