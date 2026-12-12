package com.example.fitnessclub.web.dto;

import java.util.UUID;

import com.example.fitnessclub.domain.enumerate.ReportStatus;

public record ReportTaskAcceptedResponseDto(
        UUID id,
        ReportStatus status
) {
}
