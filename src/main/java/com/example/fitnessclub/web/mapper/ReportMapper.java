package com.example.fitnessclub.web.mapper;

import java.util.List;

import com.example.fitnessclub.domain.ReportTask;
import com.example.fitnessclub.domain.enumerate.ReportStatus;
import com.example.fitnessclub.web.dto.ReportTaskAcceptedResponseDto;
import com.example.fitnessclub.web.dto.ReportTaskResponseDto;
import com.example.fitnessclub.web.dto.TrainerWorkloadRowDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class ReportMapper {

    private static final TypeReference<List<TrainerWorkloadRowDto>> WORKLOAD_ROWS_TYPE = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;

    public ReportTaskAcceptedResponseDto toAcceptedResponse(ReportTask task) {
        return new ReportTaskAcceptedResponseDto(task.getId(), task.getStatus());
    }

    public ReportTaskResponseDto toResponse(ReportTask task) {
        List<TrainerWorkloadRowDto> result = task.getStatus() == ReportStatus.DONE
                ? objectMapper.readValue(task.getResultJson(), WORKLOAD_ROWS_TYPE)
                : null;
        String error = task.getStatus() == ReportStatus.FAILED ? task.getErrorMessage() : null;
        return new ReportTaskResponseDto(
                task.getId(),
                task.getStatus(),
                task.getCreatedAt(),
                task.getStartedAt(),
                task.getFinishedAt(),
                result,
                error
        );
    }
}
