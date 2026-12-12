package com.example.fitnessclub.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.example.fitnessclub.domain.ReportTask;
import com.example.fitnessclub.domain.enumerate.ReportStatus;
import com.example.fitnessclub.exception.EntityNotFoundException;
import com.example.fitnessclub.exception.InvalidArgumentException;
import com.example.fitnessclub.exception.InvalidStateTransitionException;
import com.example.fitnessclub.exception.ServiceMessages;
import com.example.fitnessclub.repository.ReportTaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

@Service
@Transactional
@RequiredArgsConstructor
public class ReportTaskService {

    private static final String TRAINER_WORKLOAD_REPORT_TYPE = "TRAINER_WORKLOAD";
    private static final int MAX_REPORT_PERIOD_DAYS = 366;
    private static final int INCLUSIVE_END_DAY = 1;

    private final ReportTaskRepository reportTaskRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public ReportTask requestTrainerWorkload(LocalDate from, LocalDate to) {
        validatePeriod(from, to);

        ReportTask task = new ReportTask();
        task.setType(TRAINER_WORKLOAD_REPORT_TYPE);
        task.setStatus(ReportStatus.PENDING);
        task.setPeriodFrom(from);
        task.setPeriodTo(to);
        task.setCreatedAt(clock.instant());

        ReportTask savedTask = reportTaskRepository.save(task);
        eventPublisher.publishEvent(new ReportRequestedEvent(savedTask.getId()));
        return savedTask;
    }

    public void markRunning(UUID id) {
        ReportTask task = requireTask(id);
        requireStatus(task, ReportStatus.PENDING, ReportStatus.RUNNING);
        task.setStatus(ReportStatus.RUNNING);
        task.setStartedAt(clock.instant());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailedBeforeStart(UUID id) {
        ReportTask task = requireTask(id);
        requireStatus(task, ReportStatus.PENDING, ReportStatus.FAILED);
        task.setStatus(ReportStatus.FAILED);
        task.setErrorMessage(ServiceMessages.REPORT_PROCESSING_FAILED);
        task.setFinishedAt(clock.instant());
    }

    public void markDone(UUID id, String resultJson) {
        ReportTask task = requireTask(id);
        requireStatus(task, ReportStatus.RUNNING, ReportStatus.DONE);
        task.setStatus(ReportStatus.DONE);
        task.setResultJson(resultJson);
        task.setFinishedAt(clock.instant());
    }

    public void markFailed(UUID id, String message) {
        ReportTask task = requireTask(id);
        requireStatus(task, ReportStatus.RUNNING, ReportStatus.FAILED);
        task.setStatus(ReportStatus.FAILED);
        task.setErrorMessage(message);
        task.setFinishedAt(clock.instant());
    }

    @Transactional(readOnly = true)
    public ReportTask get(UUID id) {
        return requireTask(id);
    }

    private void validatePeriod(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to)) {
            throw new InvalidArgumentException(ServiceMessages.REPORT_PERIOD_INVALID);
        }
        long periodDays = ChronoUnit.DAYS.between(from, to) + INCLUSIVE_END_DAY;
        if (periodDays > MAX_REPORT_PERIOD_DAYS) {
            throw new InvalidArgumentException(ServiceMessages.REPORT_PERIOD_TOO_LONG);
        }
    }

    private void requireStatus(ReportTask task, ReportStatus expected, ReportStatus target) {
        if (task.getStatus() != expected) {
            throw new InvalidStateTransitionException(
                    ServiceMessages.REPORT_TRANSITION_NOT_ALLOWED.formatted(
                            task.getId(),
                            task.getStatus(),
                            target
                    )
            );
        }
    }

    private ReportTask requireTask(UUID id) {
        return reportTaskRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(ReportTask.class, id));
    }
}
