package com.example.fitnessclub.web.mapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.example.fitnessclub.domain.ReportTask;
import com.example.fitnessclub.domain.enumerate.ReportStatus;
import com.example.fitnessclub.web.dto.ReportTaskAcceptedResponseDto;
import com.example.fitnessclub.web.dto.ReportTaskResponseDto;
import com.example.fitnessclub.web.dto.TrainerWorkloadRowDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@JsonTest
class ReportMapperTest {

    private static final UUID TASK_ID = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");
    private static final UUID TRAINER_ID = UUID.fromString("abababab-abab-abab-abab-abababababab");
    private static final Instant CREATED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final String DONE_RESULT_JSON =
            "[{\"trainerId\":\"abababab-abab-abab-abab-abababababab\",\"trainerName\":\"Trainer\","
                    + "\"sessionsTotal\":4,\"scheduled\":1,\"completed\":2,\"cancelled\":1,"
                    + "\"totalEnrolled\":18,\"averageFillRate\":0.75}]";

    private ReportMapper reportMapper;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        reportMapper = new ReportMapper(objectMapper);
    }

    @Test
    void mapsAcceptedResponse() {
        ReportTask task = task(ReportStatus.PENDING);

        assertThat(reportMapper.toAcceptedResponse(task))
                .isEqualTo(new ReportTaskAcceptedResponseDto(TASK_ID, ReportStatus.PENDING));
    }

    @Test
    void mapsDoneTaskResultToTypedRows() {
        ReportTask task = task(ReportStatus.DONE);
        when(task.getStartedAt()).thenReturn(CREATED_AT.plusSeconds(5));
        when(task.getFinishedAt()).thenReturn(CREATED_AT.plusSeconds(10));
        when(task.getResultJson()).thenReturn(DONE_RESULT_JSON);

        ReportTaskResponseDto response = reportMapper.toResponse(task);

        assertThat(response.id()).isEqualTo(TASK_ID);
        assertThat(response.status()).isEqualTo(ReportStatus.DONE);
        assertThat(response.createdAt()).isEqualTo(CREATED_AT);
        assertThat(response.startedAt()).isEqualTo(CREATED_AT.plusSeconds(5));
        assertThat(response.finishedAt()).isEqualTo(CREATED_AT.plusSeconds(10));
        assertThat(response.result()).containsExactly(new TrainerWorkloadRowDto(
                TRAINER_ID,
                "Trainer",
                4,
                1,
                2,
                1,
                18,
                new BigDecimal("0.75")
        ));
        assertThat(response.error()).isNull();
    }

    @Test
    void omitsResultUntilTaskIsDone() {
        ReportTask task = task(ReportStatus.RUNNING);

        ReportTaskResponseDto response = reportMapper.toResponse(task);

        assertThat(response.result()).isNull();
        assertThat(response.error()).isNull();
    }

    @Test
    void mapsFailureMessageOnlyForFailedTask() {
        ReportTask task = task(ReportStatus.FAILED);
        when(task.getErrorMessage()).thenReturn("Report failed");

        ReportTaskResponseDto response = reportMapper.toResponse(task);

        assertThat(response.result()).isNull();
        assertThat(response.error()).isEqualTo("Report failed");
    }

    private ReportTask task(ReportStatus status) {
        ReportTask task = mock(ReportTask.class);
        when(task.getId()).thenReturn(TASK_ID);
        when(task.getStatus()).thenReturn(status);
        when(task.getPeriodFrom()).thenReturn(LocalDate.of(2026, 1, 1));
        when(task.getPeriodTo()).thenReturn(LocalDate.of(2026, 1, 31));
        when(task.getCreatedAt()).thenReturn(CREATED_AT);
        return task;
    }
}
