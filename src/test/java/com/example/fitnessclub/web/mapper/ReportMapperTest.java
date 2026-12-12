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
        // Given
        ReportTask task = task(ReportStatus.PENDING);

        // When
        // Then
        assertThat(reportMapper.toAcceptedResponse(task))
                .isEqualTo(new ReportTaskAcceptedResponseDto(TASK_ID, ReportStatus.PENDING));
    }

    @Test
    void mapsDoneTaskResultToTypedRows() {
        // Given
        ReportTask task = task(ReportStatus.DONE);

        // When
        ReportTaskResponseDto response = reportMapper.toResponse(task);

        // Then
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
        // Given
        ReportTask task = task(ReportStatus.RUNNING);

        // When
        ReportTaskResponseDto response = reportMapper.toResponse(task);

        // Then
        assertThat(response.result()).isNull();
        assertThat(response.error()).isNull();
    }

    @Test
    void mapsFailureMessageOnlyForFailedTask() {
        // Given
        ReportTask task = task(ReportStatus.FAILED);

        // When
        ReportTaskResponseDto response = reportMapper.toResponse(task);

        // Then
        assertThat(response.result()).isNull();
        assertThat(response.error()).isEqualTo("Report failed");
    }

    private ReportTask task(ReportStatus status) {
        if (status == ReportStatus.DONE) {
            return new ReportTask(
                    TASK_ID,
                    "TRAINER_WORKLOAD",
                    status,
                    LocalDate.of(2026, 1, 1),
                    LocalDate.of(2026, 1, 31),
                    CREATED_AT,
                    DONE_RESULT_JSON,
                    null,
                    CREATED_AT.plusSeconds(5),
                    CREATED_AT.plusSeconds(10),
                    1L
            );
        }
        if (status == ReportStatus.FAILED) {
            return new ReportTask(
                    TASK_ID,
                    "TRAINER_WORKLOAD",
                    status,
                    LocalDate.of(2026, 1, 1),
                    LocalDate.of(2026, 1, 31),
                    CREATED_AT,
                    null,
                    "Report failed",
                    null,
                    null,
                    1L
            );
        }
        return new ReportTask(
                TASK_ID,
                "TRAINER_WORKLOAD",
                status,
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 31),
                CREATED_AT,
                null,
                null,
                null,
                null,
                1L
        );
    }
}