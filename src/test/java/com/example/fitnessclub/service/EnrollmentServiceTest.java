package com.example.fitnessclub.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.fitnessclub.domain.ClassSession;
import com.example.fitnessclub.domain.Enrollment;
import com.example.fitnessclub.domain.Member;
import com.example.fitnessclub.domain.enumerate.EnrollmentStatus;
import com.example.fitnessclub.domain.enumerate.SessionStatus;
import com.example.fitnessclub.exception.BusinessRuleViolationException;
import com.example.fitnessclub.exception.EntityNotFoundException;
import com.example.fitnessclub.exception.InvalidStateTransitionException;
import com.example.fitnessclub.repository.ClassSessionRepository;
import com.example.fitnessclub.repository.EnrollmentRepository;
import com.example.fitnessclub.repository.MemberRepository;
import com.example.fitnessclub.testsupport.MockitoSaveHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnrollmentServiceTest {

    private static final UUID SESSION_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID MEMBER_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Mock
    private ClassSessionRepository classSessionRepository;
    @Mock
    private EnrollmentRepository enrollmentRepository;
    @Mock
    private MemberRepository memberRepository;

    private EnrollmentService enrollmentService;

    @BeforeEach
    void setUp() {
        enrollmentService = new EnrollmentService(
                classSessionRepository,
                enrollmentRepository,
                memberRepository,
                FIXED_CLOCK
        );
    }

    @Test
    void enrollsAtExactlyTwoHourBoundaryWithForceIncrementLockAndFixedTime() {
        // Given
        ClassSession session = session(SessionStatus.SCHEDULED, NOW.plus(Duration.ofHours(2)), 2);
        Member member = member();
        when(classSessionRepository.findByIdForEnroll(SESSION_ID)).thenReturn(Optional.of(session));
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.of(member));
        when(enrollmentRepository.existsBySessionIdAndMemberId(SESSION_ID, MEMBER_ID)).thenReturn(false);
        when(enrollmentRepository.countBySessionIdAndStatus(SESSION_ID, EnrollmentStatus.ACTIVE)).thenReturn(1L);
        when(enrollmentRepository.save(any(Enrollment.class)))
                .thenAnswer(MockitoSaveHelper.returnsArgument());

        // When
        Enrollment result = enrollmentService.enroll(SESSION_ID, MEMBER_ID);

        // Then
        assertThat(result.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        assertThat(result.getSession()).isSameAs(session);
        assertThat(result.getMember()).isSameAs(member);
        assertThat(result.getEnrolledAt()).isEqualTo(NOW);

        InOrder order = inOrder(classSessionRepository, memberRepository, enrollmentRepository);
        order.verify(classSessionRepository).findByIdForEnroll(SESSION_ID);
        order.verify(memberRepository).findById(MEMBER_ID);
        order.verify(enrollmentRepository).existsBySessionIdAndMemberId(SESSION_ID, MEMBER_ID);
        order.verify(enrollmentRepository).countBySessionIdAndStatus(SESSION_ID, EnrollmentStatus.ACTIVE);
        order.verify(enrollmentRepository).save(any(Enrollment.class));
        verifyNoMoreInteractions(classSessionRepository, memberRepository, enrollmentRepository);
    }

    @Test
    void rejectsEnrollAtOneHourFiftyNineMinutesWithoutSaving() {
        // Given
        ClassSession session = session(SessionStatus.SCHEDULED, NOW.plus(Duration.ofMinutes(119)), 2);
        when(classSessionRepository.findByIdForEnroll(SESSION_ID)).thenReturn(Optional.of(session));

        // When
        // Then
        assertThatThrownBy(() -> enrollmentService.enroll(SESSION_ID, MEMBER_ID))
                .isInstanceOf(BusinessRuleViolationException.class);

        verify(classSessionRepository).findByIdForEnroll(SESSION_ID);
        verify(enrollmentRepository, never()).save(any(Enrollment.class));
        verifyNoMoreInteractions(classSessionRepository, memberRepository, enrollmentRepository);
    }

    @Test
    void rejectsEnrollWhenSessionDoesNotExistWithoutSaving() {
        // Given
        when(classSessionRepository.findByIdForEnroll(SESSION_ID)).thenReturn(Optional.empty());

        // When
        // Then
        assertThatThrownBy(() -> enrollmentService.enroll(SESSION_ID, MEMBER_ID))
                .isInstanceOf(EntityNotFoundException.class);

        verify(classSessionRepository).findByIdForEnroll(SESSION_ID);
        verify(enrollmentRepository, never()).save(any(Enrollment.class));
        verifyNoMoreInteractions(classSessionRepository, memberRepository, enrollmentRepository);
    }

    @ParameterizedTest
    @EnumSource(value = SessionStatus.class, names = {"COMPLETED", "CANCELLED"})
    void rejectsEnrollForNonScheduledSessionWithoutSaving(SessionStatus status) {
        // Given
        ClassSession session = session(status, NOW.plus(Duration.ofHours(3)), 2);
        when(classSessionRepository.findByIdForEnroll(SESSION_ID))
                .thenReturn(Optional.of(session));

        // When
        // Then
        assertThatThrownBy(() -> enrollmentService.enroll(SESSION_ID, MEMBER_ID))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(classSessionRepository).findByIdForEnroll(SESSION_ID);
        verify(enrollmentRepository, never()).save(any(Enrollment.class));
        verifyNoMoreInteractions(classSessionRepository, memberRepository, enrollmentRepository);
    }

    @Test
    void rejectsEnrollWhenMemberDoesNotExistWithoutSaving() {
        // Given
        ClassSession session = session(SessionStatus.SCHEDULED, NOW.plus(Duration.ofHours(3)), 2);
        when(classSessionRepository.findByIdForEnroll(SESSION_ID))
                .thenReturn(Optional.of(session));
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.empty());

        // When
        // Then
        assertThatThrownBy(() -> enrollmentService.enroll(SESSION_ID, MEMBER_ID))
                .isInstanceOf(EntityNotFoundException.class);

        verify(classSessionRepository).findByIdForEnroll(SESSION_ID);
        verify(memberRepository).findById(MEMBER_ID);
        verify(enrollmentRepository, never()).save(any(Enrollment.class));
        verifyNoMoreInteractions(classSessionRepository, memberRepository, enrollmentRepository);
    }

    @Test
    void rejectsDuplicateEnrollmentWithoutSaving() {
        // Given
        ClassSession session = session(SessionStatus.SCHEDULED, NOW.plus(Duration.ofHours(3)), 2);
        when(classSessionRepository.findByIdForEnroll(SESSION_ID))
                .thenReturn(Optional.of(session));
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.of(member()));
        when(enrollmentRepository.existsBySessionIdAndMemberId(SESSION_ID, MEMBER_ID)).thenReturn(true);

        // When
        // Then
        assertThatThrownBy(() -> enrollmentService.enroll(SESSION_ID, MEMBER_ID))
                .isInstanceOf(BusinessRuleViolationException.class);

        verify(classSessionRepository).findByIdForEnroll(SESSION_ID);
        verify(memberRepository).findById(MEMBER_ID);
        verify(enrollmentRepository).existsBySessionIdAndMemberId(SESSION_ID, MEMBER_ID);
        verify(enrollmentRepository, never()).save(any(Enrollment.class));
        verifyNoMoreInteractions(classSessionRepository, memberRepository, enrollmentRepository);
    }

    @Test
    void rejectsEnrollmentWhenCapacityIsReachedWithoutSaving() {
        // Given
        ClassSession session = session(SessionStatus.SCHEDULED, NOW.plus(Duration.ofHours(3)), 2);
        when(classSessionRepository.findByIdForEnroll(SESSION_ID))
                .thenReturn(Optional.of(session));
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.of(member()));
        when(enrollmentRepository.existsBySessionIdAndMemberId(SESSION_ID, MEMBER_ID)).thenReturn(false);
        when(enrollmentRepository.countBySessionIdAndStatus(SESSION_ID, EnrollmentStatus.ACTIVE)).thenReturn(2L);

        // When
        // Then
        assertThatThrownBy(() -> enrollmentService.enroll(SESSION_ID, MEMBER_ID))
                .isInstanceOf(BusinessRuleViolationException.class);

        verify(classSessionRepository).findByIdForEnroll(SESSION_ID);
        verify(memberRepository).findById(MEMBER_ID);
        verify(enrollmentRepository).existsBySessionIdAndMemberId(SESSION_ID, MEMBER_ID);
        verify(enrollmentRepository).countBySessionIdAndStatus(SESSION_ID, EnrollmentStatus.ACTIVE);
        verify(enrollmentRepository, never()).save(any(Enrollment.class));
        verifyNoMoreInteractions(classSessionRepository, memberRepository, enrollmentRepository);
    }

    @Test
    void unenrollsAtExactlyTwoHourBoundary() {
        // Given
        ClassSession session = session(SessionStatus.SCHEDULED, NOW.plus(Duration.ofHours(2)), 2);
        Enrollment enrollment = new Enrollment(session, null, EnrollmentStatus.ACTIVE, NOW);
        when(classSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(session));
        when(enrollmentRepository.findBySessionIdAndMemberId(SESSION_ID, MEMBER_ID))
                .thenReturn(Optional.of(enrollment));

        // When
        enrollmentService.unenroll(SESSION_ID, MEMBER_ID);

        // Then
        verify(classSessionRepository).findById(SESSION_ID);
        verify(enrollmentRepository).findBySessionIdAndMemberId(SESSION_ID, MEMBER_ID);
        verify(enrollmentRepository).delete(enrollment);
        verifyNoMoreInteractions(classSessionRepository, memberRepository, enrollmentRepository);
    }

    @Test
    void rejectsUnenrollAtOneHourFiftyNineMinutesWithoutDeleting() {
        // Given
        ClassSession session = session(SessionStatus.SCHEDULED, NOW.plus(Duration.ofMinutes(119)), 2);
        when(classSessionRepository.findById(SESSION_ID))
                .thenReturn(Optional.of(session));

        // When
        // Then
        assertThatThrownBy(() -> enrollmentService.unenroll(SESSION_ID, MEMBER_ID))
                .isInstanceOf(BusinessRuleViolationException.class);

        verify(classSessionRepository).findById(SESSION_ID);
        verify(enrollmentRepository, never()).delete(any(Enrollment.class));
        verifyNoMoreInteractions(classSessionRepository, memberRepository, enrollmentRepository);
    }

    @ParameterizedTest
    @EnumSource(value = SessionStatus.class, names = {"COMPLETED", "CANCELLED"})
    void rejectsUnenrollForNonScheduledSessionWithoutDeleting(SessionStatus status) {
        // Given
        ClassSession session = session(status, NOW.plus(Duration.ofHours(3)), 2);
        when(classSessionRepository.findById(SESSION_ID))
                .thenReturn(Optional.of(session));

        // When
        // Then
        assertThatThrownBy(() -> enrollmentService.unenroll(SESSION_ID, MEMBER_ID))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(classSessionRepository).findById(SESSION_ID);
        verify(enrollmentRepository, never()).delete(any(Enrollment.class));
        verifyNoMoreInteractions(classSessionRepository, memberRepository, enrollmentRepository);
    }

    @Test
    void rejectsUnenrollWhenEnrollmentDoesNotExistWithoutDeleting() {
        // Given
        ClassSession session = session(SessionStatus.SCHEDULED, NOW.plus(Duration.ofHours(3)), 2);
        when(classSessionRepository.findById(SESSION_ID))
                .thenReturn(Optional.of(session));
        when(enrollmentRepository.findBySessionIdAndMemberId(SESSION_ID, MEMBER_ID)).thenReturn(Optional.empty());

        // When
        // Then
        assertThatThrownBy(() -> enrollmentService.unenroll(SESSION_ID, MEMBER_ID))
                .isInstanceOf(EntityNotFoundException.class);

        verify(classSessionRepository).findById(SESSION_ID);
        verify(enrollmentRepository).findBySessionIdAndMemberId(SESSION_ID, MEMBER_ID);
        verify(enrollmentRepository, never()).delete(any(Enrollment.class));
        verifyNoMoreInteractions(classSessionRepository, memberRepository, enrollmentRepository);
    }

    @Test
    void listsEnrollmentsOnlyAfterSessionExists() {
        // Given
        ClassSession session = session(SessionStatus.SCHEDULED, NOW.plus(Duration.ofHours(3)), 2);
        List<Enrollment> enrollments = List.of(
                new Enrollment(session, null, EnrollmentStatus.ACTIVE, NOW)
        );
        when(classSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(session));
        when(enrollmentRepository.findAllBySessionId(SESSION_ID)).thenReturn(enrollments);

        // When
        // Then
        assertThat(enrollmentService.list(SESSION_ID)).isSameAs(enrollments);

        verify(classSessionRepository).findById(SESSION_ID);
        verify(enrollmentRepository).findAllBySessionId(SESSION_ID);
        verifyNoMoreInteractions(classSessionRepository, memberRepository, enrollmentRepository);
    }

    @Test
    void listRejectsUnknownSessionWithoutQueryingEnrollments() {
        // Given
        when(classSessionRepository.findById(SESSION_ID)).thenReturn(Optional.empty());

        // When
        // Then
        assertThatThrownBy(() -> enrollmentService.list(SESSION_ID)).isInstanceOf(EntityNotFoundException.class);

        verify(classSessionRepository).findById(SESSION_ID);
        verifyNoInteractions(memberRepository);
        verifyNoMoreInteractions(classSessionRepository, enrollmentRepository);
    }

    private ClassSession session(SessionStatus status, Instant startTime, int capacity) {
        return mock(ClassSession.class, invocation -> switch (invocation.getMethod().getName()) {
            case "getId" -> SESSION_ID;
            case "getStatus" -> status;
            case "getStartTime" -> startTime;
            case "getCapacity" -> capacity;
            default -> null;
        });
    }

    private Member member() {
        return new Member(MEMBER_ID, "Member", "member@example.com", null, 0L);
    }
}