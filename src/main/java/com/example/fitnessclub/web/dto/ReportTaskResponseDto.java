package com.example.fitnessclub.web.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.fitnessclub.domain.enumerate.ReportStatus;
import com.fasterxml.jackson.annotation.JsonInclude;

public record ReportTaskResponseDto(
        UUID id,
        ReportStatus status,
        Instant createdAt,
        Instant startedAt,
        Instant finishedAt,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        List<TrainerWorkloadRowDto> result,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        String error
) {
}
