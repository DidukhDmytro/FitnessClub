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
    private static final String TRAINER_FIELD = "trainer";
    private static final String ID_FIELD = "id";
    private static final String START_TIME_FIELD = "startTime";
    private static final String STATUS_FIELD = "status";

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

        ClassSession session = new ClassSession();
        session.setName(name);
        session.setTrainer(trainer);
        session.setStartTime(startTime);
        session.setDurationMinutes(durationMinutes);
        session.setEndTime(endTime);
        session.setCapacity(capacity);
        session.setStatus(SessionStatus.SCHEDULED);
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

        session.setName(name);
        session.setTrainer(trainer);
        session.setStartTime(startTime);
        session.setDurationMinutes(durationMinutes);
        session.setEndTime(endTime);
        session.setCapacity(capacity);
        return session;
    }

    @Transactional(readOnly = true)
    public ClassSession get(UUID id) {
        return requireSession(id);
    }

    @Transactional(readOnly = true)
    public Page<ClassSession> list(UUID trainerId, LocalDate date, SessionStatus status, Pageable pageable) {
        List<Specification<ClassSession>> filters = new ArrayList<>();
        if (trainerId != null) {
            filters.add((root, query, builder) ->
                    builder.equal(root.get(TRAINER_FIELD).get(ID_FIELD), trainerId));
        }
        if (status != null) {
            filters.add((root, query, builder) -> builder.equal(root.get(STATUS_FIELD), status));
        }
        if (date != null) {
            Instant startOfDate = date.atStartOfDay(appZone).toInstant();
            Instant startOfNextDate = date.plusDays(DAYS_PER_DATE_RANGE).atStartOfDay(appZone).toInstant();
            filters.add((root, query, builder) -> builder.and(
                    builder.greaterThanOrEqualTo(root.get(START_TIME_FIELD), startOfDate),
                    builder.lessThan(root.get(START_TIME_FIELD), startOfNextDate)
            ));
        }

        Specification<ClassSession> specification = filters.stream()
                .reduce((first, second) -> first.and(second))
                .orElse((root, query, builder) -> builder.conjunction());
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
        session.setStatus(SessionStatus.COMPLETED);
        return session;
    }

    public ClassSession cancel(UUID id) {
        ClassSession session = requireSession(id);
        SessionServiceRules.requireScheduled(session);

        session.setStatus(SessionStatus.CANCELLED);
        for (Enrollment enrollment : enrollmentRepository.findAllBySessionId(id)) {
            if (enrollment.getStatus() == EnrollmentStatus.ACTIVE) {
                enrollment.setStatus(EnrollmentStatus.CANCELLED);
            }
        }
        return session;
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
