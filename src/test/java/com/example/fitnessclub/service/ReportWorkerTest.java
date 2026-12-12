package com.example.fitnessclub.service;

import java.time.LocalDate;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.fitnessclub.config.ReportProperties;
import com.example.fitnessclub.domain.ReportTask;
import com.example.fitnessclub.exception.ServiceMessages;
import com.example.fitnessclub.domain.enumerate.ReportStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportWorkerTest {

    private static final UUID TASK_ID = UUID.fromString("88888888-8888-8888-8888-888888888888");
    private static final LocalDate FROM = LocalDate.of(2026, 1, 1);
    private static final LocalDate TO = LocalDate.of(2026, 1, 31);
    private static final String RESULT_JSON = "[{\"sessionsTotal\":2}]";
    private static final ReportProperties REPORT_PROPERTIES =
            new ReportProperties(Duration.ZERO, new ReportProperties.ExecutorProperties(2, 4, 50));

    @Mock
    private ReportTaskService reportTaskService;
    @Mock
    private TrainerWorkloadReportCalculator calculator;
    @Mock
    private ObjectMapper objectMapper;

    private ReportWorker reportWorker;

    @BeforeEach
    void setUp() {
        reportWorker = new ReportWorker(reportTaskService, calculator, objectMapper, REPORT_PROPERTIES);
    }

    @Test
    void processesTaskAndStoresSerializedResultInOrder() throws Exception {
        // Given
        ReportTask task = new ReportTask(
                TASK_ID, "TRAINER_WORKLOAD", ReportStatus.PENDING, FROM, TO,
                Instant.EPOCH, null, null, null, null, 0L
        );
        List<TrainerWorkloadRow> rows = List.of();
        // When
        when(reportTaskService.get(TASK_ID)).thenReturn(task);
        when(calculator.calculate(FROM, TO)).thenReturn(rows);
        when(objectMapper.writeValueAsString(rows)).thenReturn(RESULT_JSON);

        reportWorker.process(new ReportRequestedEvent(TASK_ID));

        InOrder order = inOrder(reportTaskService, calculator, objectMapper);
        // Then
        order.verify(reportTaskService).markRunning(TASK_ID);
        order.verify(reportTaskService).get(TASK_ID);
        order.verify(calculator).calculate(FROM, TO);
        order.verify(objectMapper).writeValueAsString(rows);
        order.verify(reportTaskService).markDone(TASK_ID, RESULT_JSON);
        verifyNoMoreInteractions(reportTaskService, calculator, objectMapper);
    }

    @Test
    void marksTaskFailedWhenCalculationThrows() {
        // Given
        ReportTask task = new ReportTask(
                TASK_ID, "TRAINER_WORKLOAD", ReportStatus.PENDING, FROM, TO,
                Instant.EPOCH, null, null, null, null, 0L
        );
        // When
        when(reportTaskService.get(TASK_ID)).thenReturn(task);
        when(calculator.calculate(FROM, TO)).thenThrow(new IllegalStateException("internal detail"));

        reportWorker.process(new ReportRequestedEvent(TASK_ID));

        InOrder order = inOrder(reportTaskService, calculator);
        // Then
        order.verify(reportTaskService).markRunning(TASK_ID);
        order.verify(reportTaskService).get(TASK_ID);
        order.verify(calculator).calculate(FROM, TO);
        order.verify(reportTaskService).markFailed(TASK_ID, ServiceMessages.REPORT_PROCESSING_FAILED);
        verifyNoMoreInteractions(reportTaskService, calculator, objectMapper);
    }
}