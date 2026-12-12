package com.example.fitnessclub.integration;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.example.fitnessclub.domain.ClassSession;
import com.example.fitnessclub.domain.ReportTask;
import com.example.fitnessclub.domain.Trainer;
import com.example.fitnessclub.domain.enumerate.ReportStatus;
import com.example.fitnessclub.domain.enumerate.SessionStatus;
import com.example.fitnessclub.exception.ServiceMessages;
import com.example.fitnessclub.service.ClassSessionService;
import com.example.fitnessclub.service.EnrollmentService;
import com.example.fitnessclub.service.MemberService;
import com.example.fitnessclub.service.ReportTaskService;
import com.example.fitnessclub.service.TrainerService;
import com.example.fitnessclub.service.TrainerWorkloadReportCalculator;
import com.example.fitnessclub.web.mapper.ReportMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.awaitility.Awaitility.await;

@TestPropertySource(properties = "app.report.simulated-delay=PT0.5S")
class ReportWorkflowIT extends IntegrationTest {

    private static final Duration REPORT_DELAY = Duration.ofMillis(500);
    private static final Duration REPORT_WAIT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration POLL_INTERVAL = Duration.ofMillis(50);
    private static final LocalDate REPORT_FROM = LocalDate.of(2026, 2, 1);
    private static final LocalDate REPORT_TO = LocalDate.of(2026, 2, 28);
    private static final Instant SCHEDULED_START = Instant.parse("2026-02-10T10:00:00Z");
    private static final Instant COMPLETED_START = Instant.parse("2026-02-11T10:00:00Z");
    private static final Instant CANCELLED_START = Instant.parse("2026-02-12T10:00:00Z");
    private static final int SESSION_DURATION_MINUTES = 60;

    @Autowired
    private TrainerService trainerService;
    @Autowired
    private MemberService memberService;
    @Autowired
    private ClassSessionService classSessionService;
    @Autowired
    private EnrollmentService enrollmentService;
    @Autowired
    private ReportTaskService reportTaskService;
    @Autowired
    private ReportMapper reportMapper;
    @MockitoSpyBean
    private TrainerWorkloadReportCalculator calculator;

    @Test
    void requestReturnsBeforeCalculationAndPersistsCorrectWorkloadResult() {
        // Given
        Trainer trainer = createTrainer();
        var scheduledMember = createMember();
        var completedMemberOne = createMember();
        var completedMemberTwo = createMember();
        var cancelledMember = createMember();

        ClassSession scheduled = createSession(trainer, SCHEDULED_START, 2);
        // When
        enrollmentService.enroll(scheduled.getId(), scheduledMember.getId());

        ClassSession completed = createSession(trainer, COMPLETED_START, 4);
        enrollmentService.enroll(completed.getId(), completedMemberOne.getId());
        enrollmentService.enroll(completed.getId(), completedMemberTwo.getId());
        classSessionService.complete(completed.getId());

        ClassSession cancelled = createSession(trainer, CANCELLED_START, 2);
        enrollmentService.enroll(cancelled.getId(), cancelledMember.getId());
        classSessionService.cancel(cancelled.getId());

        long requestStartedAt = System.nanoTime();
        ReportTask task = reportTaskService.requestTrainerWorkload(REPORT_FROM, REPORT_TO);
        Duration requestDuration = Duration.ofNanos(System.nanoTime() - requestStartedAt);

        // Then
        assertThat(requestDuration).isLessThan(REPORT_DELAY);
        assertThat(reportTaskService.get(task.getId()).getStatus())
                .isIn(ReportStatus.PENDING, ReportStatus.RUNNING);

        await()
                .pollInterval(POLL_INTERVAL)
                .atMost(REPORT_WAIT_TIMEOUT)
                .untilAsserted(() -> assertThat(reportTaskService.get(task.getId()).getStatus())
                        .isEqualTo(ReportStatus.DONE));

        ReportTask persisted = reportTaskService.get(task.getId());
        var response = reportMapper.toResponse(persisted);
        assertThat(persisted.getResultJson()).isNotBlank();
        assertThat(response.result()).hasSize(1);
        assertThat(response.result().getFirst().trainerId()).isEqualTo(trainer.getId());
        assertThat(response.result().getFirst().sessionsTotal()).isEqualTo(3);
        assertThat(response.result().getFirst().scheduled()).isEqualTo(1);
        assertThat(response.result().getFirst().completed()).isEqualTo(1);
        assertThat(response.result().getFirst().cancelled()).isEqualTo(1);
        assertThat(response.result().getFirst().totalEnrolled()).isEqualTo(3);
        assertThat(response.result().getFirst().averageFillRate()).isEqualByComparingTo("0.33");
    }

    @Test
    void persistsFailedStatusAndSafeErrorWhenCalculatorThrows() {
        // Given
        doThrow(new IllegalStateException("Injected calculation failure"))
                .when(calculator)
                .calculate(any(LocalDate.class), any(LocalDate.class));

        // When
        ReportTask task = reportTaskService.requestTrainerWorkload(REPORT_FROM, REPORT_TO);

        // Then
        await()
                .pollInterval(POLL_INTERVAL)
                .atMost(REPORT_WAIT_TIMEOUT)
                .untilAsserted(() -> assertThat(reportTaskService.get(task.getId()).getStatus())
                        .isEqualTo(ReportStatus.FAILED));

        ReportTask failed = reportTaskService.get(task.getId());
        assertThat(failed.getErrorMessage()).isEqualTo(ServiceMessages.REPORT_PROCESSING_FAILED);
        assertThat(failed.getFinishedAt()).isNotNull();
    }

    private Trainer createTrainer() {
        String identity = UUID.randomUUID().toString();
        return trainerService.create("Report trainer " + identity, identity + "@example.com", null);
    }

    private com.example.fitnessclub.domain.Member createMember() {
        String identity = UUID.randomUUID().toString();
        return memberService.create("Report member " + identity, identity + "@example.com", null);
    }

    private ClassSession createSession(Trainer trainer, Instant startTime, int capacity) {
        return classSessionService.create(
                "Report session " + UUID.randomUUID(),
                trainer.getId(),
                startTime,
                SESSION_DURATION_MINUTES,
                capacity
        );
    }
}