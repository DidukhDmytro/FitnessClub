package com.example.fitnessclub.exception;

import lombok.experimental.UtilityClass;

@UtilityClass
public class ServiceMessages {

    public static final String TRAINER_HAS_SESSIONS = "Trainer cannot be deleted while sessions exist";
    public static final String MEMBER_HAS_ENROLLMENTS = "Member cannot be deleted while enrollments exist";
    public static final String SESSION_HAS_ENROLLMENTS = "Session cannot be deleted while enrollments exist";
    public static final String SESSION_OVERLAP = "Trainer already has a session overlapping this time";
    public static final String SESSION_CAPACITY_INVALID = "Session capacity must be at least one";
    public static final String SESSION_DURATION_INVALID = "Session duration must be between 15 and 480 minutes";
    public static final String SESSION_START_NOT_FUTURE = "Session start time must be in the future";
    public static final String SESSION_CAPACITY_BELOW_ENROLLMENTS =
            "Session capacity cannot be less than active enrollments";
    public static final String SESSION_TRANSITION_NOT_ALLOWED =
            "Session %s cannot transition from status %s";
    public static final String SESSION_FULL = "Session has reached its capacity";
    public static final String ENROLLMENT_WINDOW_CLOSED = "Enrollment is closed for this session";
    public static final String ALREADY_ENROLLED = "Member is already enrolled in this session";
    public static final String REPORT_PERIOD_INVALID = "Report start date must not be after its end date";
    public static final String REPORT_PERIOD_TOO_LONG = "Report period must not exceed 366 days";
    public static final String REPORT_TRANSITION_NOT_ALLOWED =
            "Report task %s cannot transition from %s to %s";
    public static final String REPORT_PROCESSING_FAILED = "Trainer workload report processing failed";
    public static final String REPORT_WORKER_FAILED_LOG = "Report processing failed for task %s";
    public static final String REPORT_EXECUTOR_REJECTED_LOG = "Report executor rejected task %s";
    public static final String REPORT_FAILURE_STATUS_FAILED_LOG = "Could not mark report task %s as failed";
    public static final String REPORT_FAILURE_STATUS_UPDATE = "Could not persist failed report task status";
    public static final String REPORT_CALCULATION_INTERRUPTED = "Report calculation was interrupted";
}
