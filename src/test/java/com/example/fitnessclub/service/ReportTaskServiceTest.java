package com.example.fitnessclub.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import com.example.fitnessclub.domain.ReportTask;
import com.example.fitnessclub.domain.enumerate.ReportStatus;
import com.example.fitnessclub.exception.EntityNotFoundException;
import com.example.fitnessclub.exception.InvalidArgumentException;
import com.example.fitnessclub.exception.InvalidStateTransitionException;
import com.example.fitnessclub.exception.ServiceMessages;
import com.example.fitnessclub.repository.ReportTaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportTaskServiceTest {

    private static final UUID TASK_ID = UUID.fromString("77777777-7777-7777-7777-777777777777");
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final LocalDate FROM = LocalDate.of(2025, 1, 1);
    private static final LocalDate TO = LocalDate.of(2025, 1, 31);

    @Mock
    private ReportTaskRepository reportTaskRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private ReportTaskService reportTaskService;

    @BeforeEach
    void setUp() {
        reportTaskService = new ReportTaskService(reportTaskRepository, eventPublisher, FIXED_CLOCK);
    }

    @Test
    void createsPendingTaskAndPublishesItsIdAfterSaving() {
        assignIdOnSave();

        ReportTask result = reportTaskService.requestTrainerWorkload(FROM, TO);

        assertThat(result.getId()).isEqualTo(TASK_ID);
        assertThat(result.getStatus()).isEqualTo(ReportStatus.PENDING);
        assertThat(result.getType()).isEqualTo("TRAINER_WORKLOAD");
        assertThat(result.getPeriodFrom()).isEqualTo(FROM);
        assertThat(result.getPeriodTo()).isEqualTo(TO);
        assertThat(result.getCreatedAt()).isEqualTo(NOW);
        verify(reportTaskRepository).save(any(ReportTask.class));
        verify(eventPublisher).publishEvent(new ReportRequestedEvent(TASK_ID));
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void acceptsInclusiveMaximumPeriodOf366Days() {
        LocalDate from = LocalDate.of(2025, 1, 1);
        LocalDate to = LocalDate.of(2026, 1, 1);
        when(reportTaskRepository.save(any(ReportTask.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ReportTask task = reportTaskService.requestTrainerWorkload(from, to);

        assertThat(task.getPeriodFrom()).isEqualTo(from);
        assertThat(task.getPeriodTo()).isEqualTo(to);
        verify(reportTaskRepository).save(any(ReportTask.class));
        verify(eventPublisher).publishEvent(any(ReportRequestedEvent.class));
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void rejectsPeriodLongerThan366DaysWithoutSavingOrPublishing() {
        LocalDate from = LocalDate.of(2025, 1, 1);
        LocalDate to = LocalDate.of(2026, 1, 2);

        assertThatThrownBy(() -> reportTaskService.requestTrainerWorkload(from, to))
                .isInstanceOf(InvalidArgumentException.class);

        verify(reportTaskRepository, never()).save(any(ReportTask.class));
        verifyNoInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void rejectsReversedDatePeriodWithoutSavingOrPublishing() {
        assertThatThrownBy(() -> reportTaskService.requestTrainerWorkload(TO, FROM))
                .isInstanceOf(InvalidArgumentException.class);

        verifyNoInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void rejectsNullPeriodDatesWithoutSavingOrPublishing() {
        assertThatThrownBy(() -> reportTaskService.requestTrainerWorkload(null, TO))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> reportTaskService.requestTrainerWorkload(FROM, null))
                .isInstanceOf(InvalidArgumentException.class);

        verifyNoInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void marksPendingTaskRunningWithFixedClock() {
        ReportTask task = task(ReportStatus.PENDING);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

        reportTaskService.markRunning(TASK_ID);

        assertThat(task.getStatus()).isEqualTo(ReportStatus.RUNNING);
        assertThat(task.getStartedAt()).isEqualTo(NOW);
        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @ParameterizedTest
    @EnumSource(value = ReportStatus.class, names = {"RUNNING", "DONE", "FAILED"})
    void rejectsRunningTransitionFromAnyStateExceptPending(ReportStatus status) {
        ReportTask task = task(status);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

        assertThatThrownBy(() -> reportTaskService.markRunning(TASK_ID))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void marksRunningTaskDoneWithResultAndFinishTime() {
        ReportTask task = task(ReportStatus.RUNNING);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

        reportTaskService.markDone(TASK_ID, "[{\"sessionsTotal\":1}]");

        assertThat(task.getStatus()).isEqualTo(ReportStatus.DONE);
        assertThat(task.getResultJson()).isEqualTo("[{\"sessionsTotal\":1}]");
        assertThat(task.getFinishedAt()).isEqualTo(NOW);
        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void marksPendingTaskFailedBeforeStartWithSafeMessageAndFinishTime() {
        ReportTask task = task(ReportStatus.PENDING);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

        reportTaskService.markFailedBeforeStart(TASK_ID);

        assertThat(task.getStatus()).isEqualTo(ReportStatus.FAILED);
        assertThat(task.getErrorMessage()).isEqualTo(ServiceMessages.REPORT_PROCESSING_FAILED);
        assertThat(task.getFinishedAt()).isEqualTo(NOW);
        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @ParameterizedTest
    @EnumSource(value = ReportStatus.class, names = {"RUNNING", "DONE", "FAILED"})
    void rejectsFailedBeforeStartTransitionFromAnyStateExceptPending(ReportStatus status) {
        ReportTask task = task(status);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

        assertThatThrownBy(() -> reportTaskService.markFailedBeforeStart(TASK_ID))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @ParameterizedTest
    @EnumSource(value = ReportStatus.class, names = {"PENDING", "DONE", "FAILED"})
    void rejectsDoneTransitionFromAnyStateExceptRunning(ReportStatus status) {
        ReportTask task = task(status);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

        assertThatThrownBy(() -> reportTaskService.markDone(TASK_ID, "[]"))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void marksRunningTaskFailedWithErrorAndFinishTime() {
        ReportTask task = task(ReportStatus.RUNNING);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

        reportTaskService.markFailed(TASK_ID, "Calculation failed");

        assertThat(task.getStatus()).isEqualTo(ReportStatus.FAILED);
        assertThat(task.getErrorMessage()).isEqualTo("Calculation failed");
        assertThat(task.getFinishedAt()).isEqualTo(NOW);
        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @ParameterizedTest
    @EnumSource(value = ReportStatus.class, names = {"PENDING", "DONE", "FAILED"})
    void rejectsFailedTransitionFromAnyStateExceptRunning(ReportStatus status) {
        ReportTask task = task(status);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

        assertThatThrownBy(() -> reportTaskService.markFailed(TASK_ID, "failure"))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void getReturnsTaskAndMissingTaskIsNotFound() {
        ReportTask task = task(ReportStatus.PENDING);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
        assertThat(reportTaskService.get(TASK_ID)).isSameAs(task);
        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void transitionForMissingTaskIsNotFound() {
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reportTaskService.markRunning(TASK_ID))
                .isInstanceOf(EntityNotFoundException.class);

        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    private ReportTask task(ReportStatus status) {
        assignIdOnSave();
        ReportTask task = reportTaskService.requestTrainerWorkload(FROM, TO);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
        if (status != ReportStatus.PENDING) {
            reportTaskService.markRunning(TASK_ID);
        }
        if (status == ReportStatus.DONE) {
            reportTaskService.markDone(TASK_ID, "[]");
        } else if (status == ReportStatus.FAILED) {
            reportTaskService.markFailed(TASK_ID, "failure");
        }
        reset(reportTaskRepository, eventPublisher);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
        return task;
    }

    private void assignIdOnSave() {
        when(reportTaskRepository.save(any(ReportTask.class)))
                .thenAnswer(this::assignIdToSavedTask);
    }

    private ReportTask assignIdToSavedTask(InvocationOnMock invocation) {
        ReportTask task = invocation.getArgument(0);
        ReflectionTestUtils.setField(task, "id", TASK_ID);
        return task;
    }
}
