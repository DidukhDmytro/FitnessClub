package com.example.fitnessclub.service;

import java.time.Duration;
import java.util.List;

import com.example.fitnessclub.config.ReportProperties;
import com.example.fitnessclub.domain.ReportTask;
import com.example.fitnessclub.exception.ServiceMessages;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
@Slf4j
public class ReportWorker {

    private final ReportTaskService reportTaskService;
    private final TrainerWorkloadReportCalculator calculator;
    private final ObjectMapper objectMapper;
    private final ReportProperties properties;

    @Async("reportExecutor")
    public void process(ReportRequestedEvent event) {
        try {
            reportTaskService.markRunning(event.taskId());
            ReportTask task = reportTaskService.get(event.taskId());
            applySimulatedDelay();
            List<TrainerWorkloadRow> rows = calculator.calculate(task.getPeriodFrom(), task.getPeriodTo());
            String resultJson = objectMapper.writeValueAsString(rows);
            reportTaskService.markDone(event.taskId(), resultJson);
        } catch (Exception exception) {
            log.error(ServiceMessages.REPORT_WORKER_FAILED_LOG.formatted(event.taskId()), exception);
            try {
                reportTaskService.markFailed(event.taskId(), ServiceMessages.REPORT_PROCESSING_FAILED);
            } catch (Exception failureException) {
                log.error(ServiceMessages.REPORT_FAILURE_STATUS_FAILED_LOG.formatted(event.taskId()), failureException);
                throw new IllegalStateException(ServiceMessages.REPORT_FAILURE_STATUS_UPDATE, failureException);
            }
        }
    }

    private void applySimulatedDelay() {
        Duration simulatedDelay = properties.simulatedDelay();
        if (simulatedDelay.isZero()) {
            return;
        }

        try {
            Thread.sleep(simulatedDelay);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ServiceMessages.REPORT_CALCULATION_INTERRUPTED, exception);
        }
    }
}
