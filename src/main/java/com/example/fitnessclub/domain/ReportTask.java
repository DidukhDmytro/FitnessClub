package com.example.fitnessclub.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.example.fitnessclub.domain.enumerate.ReportStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "report_tasks")
public class ReportTask {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "task_type", nullable = false, length = 50)
    private String type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportStatus status;

    @Column(name = "period_from", nullable = false)
    private LocalDate periodFrom;

    @Column(name = "period_to", nullable = false)
    private LocalDate periodTo;

    @Column(name = "result_json", columnDefinition = "TEXT")
    private String resultJson;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "created_at", nullable = false, columnDefinition = "TIMESTAMPTZ")
    private Instant createdAt;

    @Column(name = "started_at", columnDefinition = "TIMESTAMPTZ")
    private Instant startedAt;

    @Column(name = "finished_at", columnDefinition = "TIMESTAMPTZ")
    private Instant finishedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected ReportTask() {
    }

    public ReportTask(
            String type,
            ReportStatus status,
            LocalDate periodFrom,
            LocalDate periodTo,
            Instant createdAt
    ) {
        this.type = type;
        this.status = status;
        this.periodFrom = periodFrom;
        this.periodTo = periodTo;
        this.createdAt = createdAt;
    }

    public ReportTask(
            UUID id,
            String type,
            ReportStatus status,
            LocalDate periodFrom,
            LocalDate periodTo,
            Instant createdAt,
            String resultJson,
            String errorMessage,
            Instant startedAt,
            Instant finishedAt,
            long version
    ) {
        this.id = id;
        this.type = type;
        this.status = status;
        this.periodFrom = periodFrom;
        this.periodTo = periodTo;
        this.createdAt = createdAt;
        this.resultJson = resultJson;
        this.errorMessage = errorMessage;
        this.startedAt = startedAt;
        this.finishedAt = finishedAt;
        this.version = version;
    }

    public UUID getId() {
        return id;
    }

    public String getType() {
        return type;
    }

    public ReportStatus getStatus() {
        return status;
    }

    public LocalDate getPeriodFrom() {
        return periodFrom;
    }

    public LocalDate getPeriodTo() {
        return periodTo;
    }

    public String getResultJson() {
        return resultJson;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public long getVersion() {
        return version;
    }
}
