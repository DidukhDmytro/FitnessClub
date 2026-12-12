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
import com.example.fitnessclub.testsupport.MockitoSaveHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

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
        // Given
        assignIdOnSave();

        // When
        ReportTask result = reportTaskService.requestTrainerWorkload(FROM, TO);

        // Then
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
        // Given
        LocalDate from = LocalDate.of(2025, 1, 1);
        LocalDate to = LocalDate.of(2026, 1, 1);
        when(reportTaskRepository.save(any(ReportTask.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        ReportTask task = reportTaskService.requestTrainerWorkload(from, to);

        // Then
        assertThat(task.getPeriodFrom()).isEqualTo(from);
        assertThat(task.getPeriodTo()).isEqualTo(to);
        verify(reportTaskRepository).save(any(ReportTask.class));
        verify(eventPublisher).publishEvent(any(ReportRequestedEvent.class));
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void rejectsPeriodLongerThan366DaysWithoutSavingOrPublishing() {
        // Given
        LocalDate from = LocalDate.of(2025, 1, 1);
        LocalDate to = LocalDate.of(2026, 1, 2);

        // When
        // Then
        assertThatThrownBy(() -> reportTaskService.requestTrainerWorkload(from, to))
                .isInstanceOf(InvalidArgumentException.class);

        verify(reportTaskRepository, never()).save(any(ReportTask.class));
        verifyNoInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void rejectsReversedDatePeriodWithoutSavingOrPublishing() {
        // Given
        // When
        // Then
        assertThatThrownBy(() -> reportTaskService.requestTrainerWorkload(TO, FROM))
                .isInstanceOf(InvalidArgumentException.class);

        verifyNoInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void rejectsNullPeriodDatesWithoutSavingOrPublishing() {
        // Given
        // When
        // Then
        assertThatThrownBy(() -> reportTaskService.requestTrainerWorkload(null, TO))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> reportTaskService.requestTrainerWorkload(FROM, null))
                .isInstanceOf(InvalidArgumentException.class);

        verifyNoInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void marksPendingTaskRunningWithFixedClock() {
        // Given
        ReportTask task = task(ReportStatus.PENDING);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
        when(reportTaskRepository.save(any(ReportTask.class))).thenAnswer(MockitoSaveHelper.returnsArgument());

        // When
        reportTaskService.markRunning(TASK_ID);

        org.mockito.ArgumentCaptor<ReportTask> captor = org.mockito.ArgumentCaptor.forClass(ReportTask.class);
        // Then
        verify(reportTaskRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(ReportStatus.RUNNING);
        assertThat(captor.getValue().getStartedAt()).isEqualTo(NOW);
        assertThat(task.getStatus()).isEqualTo(ReportStatus.PENDING);
        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @ParameterizedTest
    @EnumSource(value = ReportStatus.class, names = {"RUNNING", "DONE", "FAILED"})
    void rejectsRunningTransitionFromAnyStateExceptPending(ReportStatus status) {
        // Given
        ReportTask task = task(status);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

        // When
        // Then
        assertThatThrownBy(() -> reportTaskService.markRunning(TASK_ID))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void marksRunningTaskDoneWithResultAndFinishTime() {
        // Given
        ReportTask task = task(ReportStatus.RUNNING);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
        when(reportTaskRepository.save(any(ReportTask.class))).thenAnswer(MockitoSaveHelper.returnsArgument());

        // When
        reportTaskService.markDone(TASK_ID, "[{\"sessionsTotal\":1}]");

        org.mockito.ArgumentCaptor<ReportTask> captor = org.mockito.ArgumentCaptor.forClass(ReportTask.class);
        // Then
        verify(reportTaskRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(ReportStatus.DONE);
        assertThat(captor.getValue().getResultJson()).isEqualTo("[{\"sessionsTotal\":1}]");
        assertThat(captor.getValue().getFinishedAt()).isEqualTo(NOW);
        assertThat(task.getStatus()).isEqualTo(ReportStatus.RUNNING);
        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void marksPendingTaskFailedBeforeStartWithSafeMessageAndFinishTime() {
        // Given
        ReportTask task = task(ReportStatus.PENDING);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
        when(reportTaskRepository.save(any(ReportTask.class))).thenAnswer(MockitoSaveHelper.returnsArgument());

        // When
        reportTaskService.markFailedBeforeStart(TASK_ID);

        org.mockito.ArgumentCaptor<ReportTask> captor = org.mockito.ArgumentCaptor.forClass(ReportTask.class);
        // Then
        verify(reportTaskRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(ReportStatus.FAILED);
        assertThat(captor.getValue().getErrorMessage()).isEqualTo(ServiceMessages.REPORT_PROCESSING_FAILED);
        assertThat(captor.getValue().getFinishedAt()).isEqualTo(NOW);
        assertThat(task.getStatus()).isEqualTo(ReportStatus.PENDING);
        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @ParameterizedTest
    @EnumSource(value = ReportStatus.class, names = {"RUNNING", "DONE", "FAILED"})
    void rejectsFailedBeforeStartTransitionFromAnyStateExceptPending(ReportStatus status) {
        // Given
        ReportTask task = task(status);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

        // When
        // Then
        assertThatThrownBy(() -> reportTaskService.markFailedBeforeStart(TASK_ID))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @ParameterizedTest
    @EnumSource(value = ReportStatus.class, names = {"PENDING", "DONE", "FAILED"})
    void rejectsDoneTransitionFromAnyStateExceptRunning(ReportStatus status) {
        // Given
        ReportTask task = task(status);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

        // When
        // Then
        assertThatThrownBy(() -> reportTaskService.markDone(TASK_ID, "[]"))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void marksRunningTaskFailedWithErrorAndFinishTime() {
        // Given
        ReportTask task = task(ReportStatus.RUNNING);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
        when(reportTaskRepository.save(any(ReportTask.class))).thenAnswer(MockitoSaveHelper.returnsArgument());

        // When
        reportTaskService.markFailed(TASK_ID, "Calculation failed");

        org.mockito.ArgumentCaptor<ReportTask> captor = org.mockito.ArgumentCaptor.forClass(ReportTask.class);
        // Then
        verify(reportTaskRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(ReportStatus.FAILED);
        assertThat(captor.getValue().getErrorMessage()).isEqualTo("Calculation failed");
        assertThat(captor.getValue().getFinishedAt()).isEqualTo(NOW);
        assertThat(task.getStatus()).isEqualTo(ReportStatus.RUNNING);
        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @ParameterizedTest
    @EnumSource(value = ReportStatus.class, names = {"PENDING", "DONE", "FAILED"})
    void rejectsFailedTransitionFromAnyStateExceptRunning(ReportStatus status) {
        // Given
        ReportTask task = task(status);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

        // When
        // Then
        assertThatThrownBy(() -> reportTaskService.markFailed(TASK_ID, "failure"))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void getReturnsTaskAndMissingTaskIsNotFound() {
        // Given
        ReportTask task = task(ReportStatus.PENDING);
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
        // When
        // Then
        assertThat(reportTaskService.get(TASK_ID)).isSameAs(task);
        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    @Test
    void transitionForMissingTaskIsNotFound() {
        // Given
        when(reportTaskRepository.findById(TASK_ID)).thenReturn(Optional.empty());

        // When
        // Then
        assertThatThrownBy(() -> reportTaskService.markRunning(TASK_ID))
                .isInstanceOf(EntityNotFoundException.class);

        verify(reportTaskRepository).findById(TASK_ID);
        verifyNoMoreInteractions(reportTaskRepository, eventPublisher);
    }

    private ReportTask task(ReportStatus status) {
        Instant startedAt = status == ReportStatus.PENDING ? null : NOW;
        Instant finishedAt = status == ReportStatus.DONE || status == ReportStatus.FAILED ? NOW : null;
        String resultJson = status == ReportStatus.DONE ? "[]" : null;
        String errorMessage = status == ReportStatus.FAILED ? "failure" : null;
        return new ReportTask(
                TASK_ID,
                "TRAINER_WORKLOAD",
                status,
                FROM,
                TO,
                NOW,
                resultJson,
                errorMessage,
                startedAt,
                finishedAt,
                3L
        );
    }

    private void assignIdOnSave() {
        when(reportTaskRepository.save(any(ReportTask.class)))
                .thenAnswer(invocation -> {
                    ReportTask task = invocation.getArgument(0);
                    return new ReportTask(
                            TASK_ID,
                            task.getType(),
                            task.getStatus(),
                            task.getPeriodFrom(),
                            task.getPeriodTo(),
                            task.getCreatedAt(),
                            task.getResultJson(),
                            task.getErrorMessage(),
                            task.getStartedAt(),
                            task.getFinishedAt(),
                            task.getVersion()
                    );
                });
    }
}