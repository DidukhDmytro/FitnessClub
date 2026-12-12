package com.example.fitnessclub.integration;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.example.fitnessclub.domain.ClassSession;
import com.example.fitnessclub.domain.Trainer;
import com.example.fitnessclub.domain.enumerate.EnrollmentStatus;
import com.example.fitnessclub.domain.enumerate.SessionStatus;
import com.example.fitnessclub.exception.BusinessRuleViolationException;
import com.example.fitnessclub.exception.InvalidStateTransitionException;
import com.example.fitnessclub.repository.ClassSessionRepository;
import com.example.fitnessclub.repository.EnrollmentRepository;
import com.example.fitnessclub.repository.MemberRepository;
import com.example.fitnessclub.repository.TrainerRepository;
import com.example.fitnessclub.service.ClassSessionService;
import com.example.fitnessclub.service.EnrollmentService;
import com.example.fitnessclub.service.MemberService;
import com.example.fitnessclub.service.TrainerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SessionLifecycleIT extends IntegrationTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant SESSION_START = Instant.parse("2026-03-01T10:00:00Z");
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
    private ClassSessionRepository classSessionRepository;
    @Autowired
    private EnrollmentRepository enrollmentRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private TrainerRepository trainerRepository;

    @Test
    void createsUpdatesEnrollsAndCompletesSession() {
        // Given
        Trainer trainer = createTrainer();
        var member = createMember();
        // When
        ClassSession session = classSessionService.create(
                "Initial session",
                trainer.getId(),
                SESSION_START,
                SESSION_DURATION_MINUTES,
                2
        );
        Instant updatedStart = SESSION_START.plus(Duration.ofDays(1));

        ClassSession updated = classSessionService.update(
                session.getId(),
                "Updated session",
                trainer.getId(),
                updatedStart,
                SESSION_DURATION_MINUTES,
                2
        );
        var enrollment = enrollmentService.enroll(updated.getId(), member.getId());
        ClassSession completed = classSessionService.complete(updated.getId());

        // Then
        assertThat(updated.getEndTime()).isEqualTo(updatedStart.plus(Duration.ofMinutes(SESSION_DURATION_MINUTES)));
        assertThat(completed.getStatus()).isEqualTo(SessionStatus.COMPLETED);
        assertThat(enrollmentRepository.findById(enrollment.getId()))
                .get()
                .extracting(existing -> existing.getStatus())
                .isEqualTo(EnrollmentStatus.ACTIVE);
        assertThat(classSessionRepository.findById(updated.getId()))
                .get()
                .extracting(ClassSession::getStatus)
                .isEqualTo(SessionStatus.COMPLETED);
    }

    @Test
    void enrollsUpToCapacityAndLeavesDatabaseUnchangedAfterRejection() {
        // Given
        Trainer trainer = createTrainer();
        var firstMember = createMember();
        var secondMember = createMember();
        ClassSession session = createSession(trainer, SESSION_START, 1);
        // When
        enrollmentService.enroll(session.getId(), firstMember.getId());

        // Then
        assertThatThrownBy(() -> enrollmentService.enroll(session.getId(), secondMember.getId()))
                .isInstanceOf(BusinessRuleViolationException.class);

        assertThat(enrollmentRepository.countBySessionIdAndStatus(session.getId(), EnrollmentStatus.ACTIVE)).isEqualTo(1);
        assertThat(enrollmentRepository.existsBySessionIdAndMemberId(session.getId(), firstMember.getId())).isTrue();
        assertThat(enrollmentRepository.existsBySessionIdAndMemberId(session.getId(), secondMember.getId())).isFalse();
    }

    @Test
    void closedEnrollmentWindowDoesNotChangeDatabaseState() {
        // Given
        Trainer trainer = createTrainer();
        var member = createMember();
        ClassSession session = createSession(trainer, FIXED_NOW.plus(Duration.ofMinutes(119)), 2);

        // When
        // Then
        assertThatThrownBy(() -> enrollmentService.enroll(session.getId(), member.getId()))
                .isInstanceOf(BusinessRuleViolationException.class);

        assertThat(enrollmentRepository.countBySessionIdAndStatus(session.getId(), EnrollmentStatus.ACTIVE)).isZero();
        assertThat(enrollmentRepository.existsBySessionIdAndMemberId(session.getId(), member.getId())).isFalse();
    }

    @Test
    void forbiddenTransitionLeavesPersistedStatusUnchanged() {
        // Given
        Trainer trainer = createTrainer();
        ClassSession session = createSession(trainer, SESSION_START, 2);
        // When
        classSessionService.complete(session.getId());

        // Then
        assertThatThrownBy(() -> classSessionService.cancel(session.getId()))
                .isInstanceOf(InvalidStateTransitionException.class);

        assertThat(classSessionRepository.findById(session.getId()))
                .get()
                .extracting(ClassSession::getStatus)
                .isEqualTo(SessionStatus.COMPLETED);
    }

    @Test
    void cancellationMarksEveryActiveEnrollmentCancelled() {
        // Given
        Trainer trainer = createTrainer();
        var firstMember = createMember();
        var secondMember = createMember();
        ClassSession session = createSession(trainer, SESSION_START, 2);
        // When
        enrollmentService.enroll(session.getId(), firstMember.getId());
        enrollmentService.enroll(session.getId(), secondMember.getId());

        classSessionService.cancel(session.getId());

        // Then
        assertThat(classSessionRepository.findById(session.getId()))
                .get()
                .extracting(ClassSession::getStatus)
                .isEqualTo(SessionStatus.CANCELLED);
        assertThat(enrollmentRepository.findAllBySessionId(session.getId()))
                .extracting(enrollment -> enrollment.getStatus())
                .containsOnly(EnrollmentStatus.CANCELLED);
        assertThat(enrollmentRepository.countBySessionIdAndStatus(session.getId(), EnrollmentStatus.ACTIVE)).isZero();
    }

    @Test
    void rejectedDeletesWithDependantsLeaveEntitiesAndRelationsPersisted() {
        // Given
        Trainer trainer = createTrainer();
        var member = createMember();
        ClassSession session = createSession(trainer, SESSION_START, 1);
        // When
        enrollmentService.enroll(session.getId(), member.getId());

        // Then
        assertThatThrownBy(() -> classSessionService.delete(session.getId()))
                .isInstanceOf(BusinessRuleViolationException.class);
        assertThat(classSessionRepository.findById(session.getId())).isPresent();
        assertThat(enrollmentRepository.countBySessionIdAndStatus(session.getId(), EnrollmentStatus.ACTIVE)).isEqualTo(1);

        assertThatThrownBy(() -> trainerService.delete(trainer.getId()))
                .isInstanceOf(BusinessRuleViolationException.class);
        assertThat(trainerRepository.findById(trainer.getId())).isPresent();
        assertThat(classSessionRepository.existsByTrainerId(trainer.getId())).isTrue();

        assertThatThrownBy(() -> memberService.delete(member.getId()))
                .isInstanceOf(BusinessRuleViolationException.class);
        assertThat(memberRepository.findById(member.getId())).isPresent();
        assertThat(enrollmentRepository.existsByMemberId(member.getId())).isTrue();
    }

    private Trainer createTrainer() {
        String identity = UUID.randomUUID().toString();
        return trainerService.create("Trainer " + identity, identity + "@example.com", null);
    }

    private com.example.fitnessclub.domain.Member createMember() {
        String identity = UUID.randomUUID().toString();
        return memberService.create("Member " + identity, identity + "@example.com", null);
    }

    private ClassSession createSession(Trainer trainer, Instant startTime, int capacity) {
        return classSessionService.create(
                "Session " + UUID.randomUUID(),
                trainer.getId(),
                startTime,
                SESSION_DURATION_MINUTES,
                capacity
        );
    }
}