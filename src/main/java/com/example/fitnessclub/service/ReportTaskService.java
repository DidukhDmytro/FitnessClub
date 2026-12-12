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

        ReportTask task = new ReportTask(
                TRAINER_WORKLOAD_REPORT_TYPE,
                ReportStatus.PENDING,
                from,
                to,
                clock.instant()
        );

        ReportTask savedTask = reportTaskRepository.save(task);
        eventPublisher.publishEvent(new ReportRequestedEvent(savedTask.getId()));
        return savedTask;
    }

    public ReportTask markRunning(UUID id) {
        ReportTask task = requireTask(id);
        requireStatus(task, ReportStatus.PENDING, ReportStatus.RUNNING);
        ReportTask running = copyRunning(task);
        return reportTaskRepository.save(running);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ReportTask markFailedBeforeStart(UUID id) {
        ReportTask task = requireTask(id);
        requireStatus(task, ReportStatus.PENDING, ReportStatus.FAILED);
        ReportTask failed = copyFailedBeforeStart(task);
        return reportTaskRepository.save(failed);
    }

    public ReportTask markDone(UUID id, String resultJson) {
        ReportTask task = requireTask(id);
        requireStatus(task, ReportStatus.RUNNING, ReportStatus.DONE);
        ReportTask done = copyDone(task, resultJson);
        return reportTaskRepository.save(done);
    }

    public ReportTask markFailed(UUID id, String message) {
        ReportTask task = requireTask(id);
        requireStatus(task, ReportStatus.RUNNING, ReportStatus.FAILED);
        ReportTask failed = copyFailed(task, message);
        return reportTaskRepository.save(failed);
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

    private ReportTask copyRunning(ReportTask task) {
        return new ReportTask(
                task.getId(),
                task.getType(),
                ReportStatus.RUNNING,
                task.getPeriodFrom(),
                task.getPeriodTo(),
                task.getCreatedAt(),
                task.getResultJson(),
                task.getErrorMessage(),
                clock.instant(),
                task.getFinishedAt(),
                task.getVersion()
        );
    }

    private ReportTask copyDone(ReportTask task, String resultJson) {
        return new ReportTask(
                task.getId(),
                task.getType(),
                ReportStatus.DONE,
                task.getPeriodFrom(),
                task.getPeriodTo(),
                task.getCreatedAt(),
                resultJson,
                task.getErrorMessage(),
                task.getStartedAt(),
                clock.instant(),
                task.getVersion()
        );
    }

    private ReportTask copyFailed(ReportTask task, String message) {
        return new ReportTask(
                task.getId(),
                task.getType(),
                ReportStatus.FAILED,
                task.getPeriodFrom(),
                task.getPeriodTo(),
                task.getCreatedAt(),
                task.getResultJson(),
                message,
                task.getStartedAt(),
                clock.instant(),
                task.getVersion()
        );
    }

    private ReportTask copyFailedBeforeStart(ReportTask task) {
        return new ReportTask(
                task.getId(),
                task.getType(),
                ReportStatus.FAILED,
                task.getPeriodFrom(),
                task.getPeriodTo(),
                task.getCreatedAt(),
                task.getResultJson(),
                ServiceMessages.REPORT_PROCESSING_FAILED,
                task.getStartedAt(),
                clock.instant(),
                task.getVersion()
        );
    }
}
