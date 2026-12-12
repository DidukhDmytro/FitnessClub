package com.example.fitnessclub.integration;

import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.example.fitnessclub.domain.ReportTask;
import com.example.fitnessclub.domain.enumerate.ReportStatus;
import com.example.fitnessclub.exception.ServiceMessages;
import com.example.fitnessclub.service.ReportTaskService;
import com.example.fitnessclub.service.TrainerWorkloadReportCalculator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.mockito.invocation.InvocationOnMock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.awaitility.Awaitility.await;

@TestPropertySource(properties = {
        "app.report.simulated-delay=PT0S",
        "app.report.executor.core-pool-size=1",
        "app.report.executor.max-pool-size=1",
        "app.report.executor.queue-capacity=0"
})
class ReportExecutorRejectionIT extends IntegrationTest {

    private static final LocalDate REPORT_FROM = LocalDate.of(2026, 2, 1);
    private static final LocalDate REPORT_TO = LocalDate.of(2026, 2, 28);
    private static final Duration WAIT_TIMEOUT = Duration.ofSeconds(10);

    @Autowired
    private ReportTaskService reportTaskService;
    @MockitoSpyBean
    private TrainerWorkloadReportCalculator calculator;

    @Test
    void rejectedReportSubmissionIsPersistedAsFailed() throws Exception {
        // Given
        CountDownLatch firstCalculationStarted = new CountDownLatch(1);
        CountDownLatch releaseFirstCalculation = new CountDownLatch(1);
        doAnswer(invocation -> delayFirstCalculation(
                invocation,
                firstCalculationStarted,
                releaseFirstCalculation
        )).when(calculator).calculate(any(LocalDate.class), any(LocalDate.class));

        // When
        ReportTask firstTask = reportTaskService.requestTrainerWorkload(REPORT_FROM, REPORT_TO);
        try {
            // Then
            assertThat(firstCalculationStarted.await(WAIT_TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();

            ReportTask rejectedTask = reportTaskService.requestTrainerWorkload(REPORT_FROM, REPORT_TO);

            assertThat(reportTaskService.get(rejectedTask.getId()).getStatus()).isEqualTo(ReportStatus.FAILED);
            assertThat(reportTaskService.get(rejectedTask.getId()).getErrorMessage())
                    .isEqualTo(ServiceMessages.REPORT_PROCESSING_FAILED);
            assertThat(reportTaskService.get(rejectedTask.getId()).getFinishedAt()).isNotNull();
        } finally {
            releaseFirstCalculation.countDown();
        }

        await()
                .atMost(WAIT_TIMEOUT)
                .untilAsserted(() -> assertThat(reportTaskService.get(firstTask.getId()).getStatus())
                        .isEqualTo(ReportStatus.DONE));
    }

    private Object delayFirstCalculation(
            InvocationOnMock invocation,
            CountDownLatch firstCalculationStarted,
            CountDownLatch releaseFirstCalculation
    ) throws Throwable {
        firstCalculationStarted.countDown();
        releaseFirstCalculation.await();
        return invocation.callRealMethod();
    }
}