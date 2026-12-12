package com.example.fitnessclub.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.example.fitnessclub.domain.ClassSession;
import com.example.fitnessclub.domain.Enrollment;
import com.example.fitnessclub.domain.Trainer;
import com.example.fitnessclub.domain.enumerate.EnrollmentStatus;
import com.example.fitnessclub.domain.enumerate.SessionStatus;
import com.example.fitnessclub.exception.BusinessRuleViolationException;
import com.example.fitnessclub.exception.EntityNotFoundException;
import com.example.fitnessclub.exception.InvalidArgumentException;
import com.example.fitnessclub.exception.ServiceMessages;
import com.example.fitnessclub.repository.ClassSessionRepository;
import com.example.fitnessclub.repository.ClassSessionSpecifications;
import com.example.fitnessclub.repository.EnrollmentRepository;
import com.example.fitnessclub.repository.TrainerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class ClassSessionService {

    private static final int MIN_CAPACITY = 1;
    private static final int MIN_DURATION_MINUTES = 15;
    private static final int MAX_DURATION_MINUTES = 480;
    private static final int DAYS_PER_DATE_RANGE = 1;

    private final ClassSessionRepository classSessionRepository;
    private final TrainerRepository trainerRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final Clock clock;
    private final ZoneId appZone;

    public ClassSession create(String name, UUID trainerId, Instant startTime, int durationMinutes, int capacity) {
        validateSessionFields(durationMinutes, capacity);
        if (startTime == null || !startTime.isAfter(clock.instant())) {
            throw new BusinessRuleViolationException(ServiceMessages.SESSION_START_NOT_FUTURE);
        }

        Trainer trainer = requireTrainer(trainerId);
        Instant endTime = calculateEndTime(startTime, durationMinutes);
        requireNoOverlap(trainerId, startTime, endTime, null);

        ClassSession session = new ClassSession(
                name,
                trainer,
                startTime,
                durationMinutes,
                endTime,
                capacity,
                SessionStatus.SCHEDULED
        );
        return classSessionRepository.save(session);
    }

    public ClassSession update(
            UUID id,
            String name,
            UUID trainerId,
            Instant startTime,
            int durationMinutes,
            int capacity
    ) {
        ClassSession session = requireSession(id);
        SessionServiceRules.requireScheduled(session);
        validateSessionFields(durationMinutes, capacity);

        Trainer trainer = requireTrainer(trainerId);
        long activeEnrollments = enrollmentRepository.countBySessionIdAndStatus(id, EnrollmentStatus.ACTIVE);
        if (capacity < activeEnrollments) {
            throw new BusinessRuleViolationException(ServiceMessages.SESSION_CAPACITY_BELOW_ENROLLMENTS);
        }

        Instant endTime = calculateEndTime(startTime, durationMinutes);
        requireNoOverlap(trainerId, startTime, endTime, id);

        ClassSession updated = copyWithChanges(
                session,
                name,
                trainer,
                startTime,
                durationMinutes,
                endTime,
                capacity
        );
        return classSessionRepository.save(updated);
    }

    @Transactional(readOnly = true)
    public ClassSession get(UUID id) {
        return requireSession(id);
    }

    @Transactional(readOnly = true)
    public Page<ClassSession> list(UUID trainerId, LocalDate date, SessionStatus status, Pageable pageable) {
        Specification<ClassSession> specification = Specification.unrestricted();
        if (trainerId != null) {
            specification = specification.and(ClassSessionSpecifications.hasTrainer(trainerId));
        }
        if (status != null) {
            specification = specification.and(ClassSessionSpecifications.hasStatus(status));
        }
        if (date != null) {
            Instant startOfDate = date.atStartOfDay(appZone).toInstant();
            Instant startOfNextDate = date.plusDays(DAYS_PER_DATE_RANGE).atStartOfDay(appZone).toInstant();
            specification = specification.and(
                    ClassSessionSpecifications.startsBetween(startOfDate, startOfNextDate)
            );
        }
        return classSessionRepository.findAll(specification, pageable);
    }

    public void delete(UUID id) {
        ClassSession session = requireSession(id);
        if (enrollmentRepository.existsBySessionId(id)) {
            throw new BusinessRuleViolationException(ServiceMessages.SESSION_HAS_ENROLLMENTS);
        }
        classSessionRepository.delete(session);
    }

    public ClassSession complete(UUID id) {
        ClassSession session = requireSession(id);
        SessionServiceRules.requireScheduled(session);
        ClassSession completed = copyWithStatus(session, SessionStatus.COMPLETED);
        return classSessionRepository.save(completed);
    }

    public ClassSession cancel(UUID id) {
        ClassSession session = requireSession(id);
        SessionServiceRules.requireScheduled(session);

        ClassSession cancelled = copyWithStatus(session, SessionStatus.CANCELLED);
        ClassSession saved = classSessionRepository.save(cancelled);
        List<Enrollment> cancelledEnrollments = new ArrayList<>();
        for (Enrollment enrollment : enrollmentRepository.findAllBySessionId(id)) {
            if (enrollment.getStatus() == EnrollmentStatus.ACTIVE) {
                Enrollment cancelledEnrollment = new Enrollment(
                        enrollment.getId(),
                        enrollment.getSession(),
                        enrollment.getMember(),
                        EnrollmentStatus.CANCELLED,
                        enrollment.getEnrolledAt()
                );
                cancelledEnrollments.add(cancelledEnrollment);
            }
        }
        enrollmentRepository.saveAll(cancelledEnrollments);
        return saved;
    }

    private ClassSession copyWithStatus(ClassSession session, SessionStatus status) {
        return new ClassSession(
                session.getId(),
                session.getName(),
                session.getTrainer(),
                session.getStartTime(),
                session.getDurationMinutes(),
                session.getEndTime(),
                session.getCapacity(),
                status,
                session.getVersion()
        );
    }

    private ClassSession copyWithChanges(
            ClassSession session,
            String name,
            Trainer trainer,
            Instant startTime,
            int durationMinutes,
            Instant endTime,
            int capacity
    ) {
        return new ClassSession(
                session.getId(),
                name,
                trainer,
                startTime,
                durationMinutes,
                endTime,
                capacity,
                session.getStatus(),
                session.getVersion()
        );
    }

    private void validateSessionFields(int durationMinutes, int capacity) {
        if (capacity < MIN_CAPACITY) {
            throw new InvalidArgumentException(ServiceMessages.SESSION_CAPACITY_INVALID);
        }
        if (durationMinutes < MIN_DURATION_MINUTES || durationMinutes > MAX_DURATION_MINUTES) {
            throw new InvalidArgumentException(ServiceMessages.SESSION_DURATION_INVALID);
        }
    }

    private void requireNoOverlap(UUID trainerId, Instant startTime, Instant endTime, UUID excludedSessionId) {
        boolean overlaps;
        if (excludedSessionId == null) {
            overlaps = classSessionRepository.existsByTrainerIdAndStatusNotAndStartTimeLessThanAndEndTimeGreaterThan(
                    trainerId,
                    SessionStatus.CANCELLED,
                    endTime,
                    startTime
            );
        } else {
            overlaps = classSessionRepository
                    .existsByTrainerIdAndStatusNotAndIdNotAndStartTimeLessThanAndEndTimeGreaterThan(
                            trainerId,
                            SessionStatus.CANCELLED,
                            excludedSessionId,
                            endTime,
                            startTime
                    );
        }
        if (overlaps) {
            throw new BusinessRuleViolationException(ServiceMessages.SESSION_OVERLAP);
        }
    }

    private Instant calculateEndTime(Instant startTime, int durationMinutes) {
        return startTime.plus(Duration.ofMinutes(durationMinutes));
    }

    private ClassSession requireSession(UUID id) {
        return classSessionRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(ClassSession.class, id));
    }

    private Trainer requireTrainer(UUID id) {
        return trainerRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(Trainer.class, id));
    }
}
