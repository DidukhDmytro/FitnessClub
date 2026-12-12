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
import com.example.fitnessclub.domain.Trainer;
import com.example.fitnessclub.domain.enumerate.EnrollmentStatus;
import com.example.fitnessclub.domain.enumerate.SessionStatus;
import com.example.fitnessclub.exception.BusinessRuleViolationException;
import com.example.fitnessclub.exception.EntityNotFoundException;
import com.example.fitnessclub.exception.InvalidArgumentException;
import com.example.fitnessclub.exception.InvalidStateTransitionException;
import com.example.fitnessclub.repository.ClassSessionRepository;
import com.example.fitnessclub.repository.EnrollmentRepository;
import com.example.fitnessclub.repository.MemberRepository;
import com.example.fitnessclub.repository.TrainerRepository;
import com.example.fitnessclub.testsupport.MockitoSaveHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClassSessionServiceTest {

    private static final UUID SESSION_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID TRAINER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID MEMBER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID SECOND_MEMBER_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final int VALID_DURATION_MINUTES = 60;
    private static final int VALID_CAPACITY = 10;

    @Mock
    private ClassSessionRepository classSessionRepository;
    @Mock
    private TrainerRepository trainerRepository;
    @Mock
    private EnrollmentRepository enrollmentRepository;
    @Mock
    private MemberRepository memberRepository;

    private ClassSessionService classSessionService;

    @BeforeEach
    void setUp() {
        classSessionService = new ClassSessionService(
                classSessionRepository,
                trainerRepository,
                enrollmentRepository,
                FIXED_CLOCK,
                ZoneOffset.UTC
        );
    }

    @Test
    void createsScheduledSessionWithCalculatedEndTimeAndAllowsBackToBackStart() {
        // Given
        Trainer trainer = trainer();
        Instant startTime = NOW.plus(Duration.ofHours(3));
        Instant endTime = startTime.plus(Duration.ofMinutes(VALID_DURATION_MINUTES));
        when(trainerRepository.findById(TRAINER_ID)).thenReturn(Optional.of(trainer));
        when(classSessionRepository
                .existsByTrainerIdAndStatusNotAndStartTimeLessThanAndEndTimeGreaterThan(
                        TRAINER_ID,
                        SessionStatus.CANCELLED,
                        endTime,
                        startTime
                ))
                .thenReturn(false);
        when(classSessionRepository.save(any(ClassSession.class)))
                .thenAnswer(MockitoSaveHelper.returnsArgument());

        // When
        ClassSession result = classSessionService.create(
                "Morning class",
                TRAINER_ID,
                startTime,
                VALID_DURATION_MINUTES,
                VALID_CAPACITY
        );

        // Then
        assertThat(result.getStatus()).isEqualTo(SessionStatus.SCHEDULED);
        assertThat(result.getEndTime()).isEqualTo(endTime);
        assertThat(result.getTrainer()).isSameAs(trainer);

        InOrder order = inOrder(trainerRepository, classSessionRepository);
        order.verify(trainerRepository).findById(TRAINER_ID);
        order.verify(classSessionRepository)
                .existsByTrainerIdAndStatusNotAndStartTimeLessThanAndEndTimeGreaterThan(
                        TRAINER_ID,
                        SessionStatus.CANCELLED,
                        endTime,
                        startTime
                );
        order.verify(classSessionRepository).save(any(ClassSession.class));
        verifyNoMoreInteractions(trainerRepository, classSessionRepository, enrollmentRepository);
    }

    @Test
    void excludesCancelledSessionsFromOverlapCheck() {
        // Given
        Trainer trainer = trainer();
        Instant startTime = NOW.plus(Duration.ofHours(4));
        Instant endTime = startTime.plus(Duration.ofMinutes(VALID_DURATION_MINUTES));
        when(trainerRepository.findById(TRAINER_ID)).thenReturn(Optional.of(trainer));
        when(classSessionRepository
                .existsByTrainerIdAndStatusNotAndStartTimeLessThanAndEndTimeGreaterThan(
                        TRAINER_ID,
                        SessionStatus.CANCELLED,
                        endTime,
                        startTime
                ))
                .thenReturn(false);
        when(classSessionRepository.save(any(ClassSession.class)))
                .thenAnswer(MockitoSaveHelper.returnsArgument());

        // When
        classSessionService.create("New class", TRAINER_ID, startTime, VALID_DURATION_MINUTES, VALID_CAPACITY);

        // Then
        verify(classSessionRepository)
                .existsByTrainerIdAndStatusNotAndStartTimeLessThanAndEndTimeGreaterThan(
                        TRAINER_ID,
                        SessionStatus.CANCELLED,
                        endTime,
                        startTime
                );
        verify(classSessionRepository).save(any(ClassSession.class));
        verifyNoMoreInteractions(trainerRepository, classSessionRepository, enrollmentRepository);
    }

    @Test
    void rejectsCreateWhenActiveSessionOverlapsWithoutSaving() {
        // Given
        Trainer trainer = trainer();
        Instant startTime = NOW.plus(Duration.ofHours(3));
        Instant endTime = startTime.plus(Duration.ofMinutes(VALID_DURATION_MINUTES));
        when(trainerRepository.findById(TRAINER_ID)).thenReturn(Optional.of(trainer));
        when(classSessionRepository
                .existsByTrainerIdAndStatusNotAndStartTimeLessThanAndEndTimeGreaterThan(
                        TRAINER_ID,
                        SessionStatus.CANCELLED,
                        endTime,
                        startTime
                ))
                .thenReturn(true);

        // When
        // Then
        assertThatThrownBy(() -> classSessionService.create(
                "Overlapping class",
                TRAINER_ID,
                startTime,
                VALID_DURATION_MINUTES,
                VALID_CAPACITY
        )).isInstanceOf(BusinessRuleViolationException.class);

        verify(trainerRepository).findById(TRAINER_ID);
        verify(classSessionRepository)
                .existsByTrainerIdAndStatusNotAndStartTimeLessThanAndEndTimeGreaterThan(
                        TRAINER_ID,
                        SessionStatus.CANCELLED,
                        endTime,
                        startTime
                );
        verify(classSessionRepository, never()).save(any(ClassSession.class));
        verifyNoMoreInteractions(trainerRepository, classSessionRepository, enrollmentRepository);
    }

    @Test
    void rejectsCreateForPastStartWithoutRepositoryCalls() {
        // Given
        // When
        // Then
        assertThatThrownBy(() -> classSessionService.create(
                "Past class",
                TRAINER_ID,
                NOW.minusSeconds(1),
                VALID_DURATION_MINUTES,
                VALID_CAPACITY
        )).isInstanceOf(BusinessRuleViolationException.class);

        verifyNoInteractions(trainerRepository, classSessionRepository, enrollmentRepository);
    }

    @Test
    void rejectsCreateForStartExactlyNowWithoutRepositoryCalls() {
        // Given
        // When
        // Then
        assertThatThrownBy(() -> classSessionService.create(
                "Current class",
                TRAINER_ID,
                NOW,
                VALID_DURATION_MINUTES,
                VALID_CAPACITY
        )).isInstanceOf(BusinessRuleViolationException.class);

        verifyNoInteractions(trainerRepository, classSessionRepository, enrollmentRepository);
    }

    @Test
    void rejectsInvalidCapacityWithoutRepositoryCalls() {
        // Given
        // When
        // Then
        assertThatThrownBy(() -> classSessionService.create(
                "Invalid capacity",
                TRAINER_ID,
                NOW.plusSeconds(60),
                VALID_DURATION_MINUTES,
                0
        )).isInstanceOf(InvalidArgumentException.class);

        verifyNoInteractions(trainerRepository, classSessionRepository, enrollmentRepository);
    }

    @Test
    void rejectsDurationBelowMinimumWithoutRepositoryCalls() {
        // Given
        // When
        // Then
        assertThatThrownBy(() -> classSessionService.create(
                "Short class",
                TRAINER_ID,
                NOW.plusSeconds(60),
                14,
                VALID_CAPACITY
        )).isInstanceOf(InvalidArgumentException.class);

        verifyNoInteractions(trainerRepository, classSessionRepository, enrollmentRepository);
    }

    @Test
    void rejectsDurationAboveMaximumWithoutRepositoryCalls() {
        // Given
        // When
        // Then
        assertThatThrownBy(() -> classSessionService.create(
                "Long class",
                TRAINER_ID,
                NOW.plusSeconds(60),
                481,
                VALID_CAPACITY
        )).isInstanceOf(InvalidArgumentException.class);

        verifyNoInteractions(trainerRepository, classSessionRepository, enrollmentRepository);
    }

    @ParameterizedTest
    @ValueSource(ints = {15, 480})
    void acceptsDurationAndCapacityBoundaries(int durationMinutes) {
        // Given
        Trainer trainer = trainer();
        Instant startTime = NOW.plus(Duration.ofHours(3));
        Instant endTime = startTime.plus(Duration.ofMinutes(durationMinutes));
        when(trainerRepository.findById(TRAINER_ID)).thenReturn(Optional.of(trainer));
        when(classSessionRepository
                .existsByTrainerIdAndStatusNotAndStartTimeLessThanAndEndTimeGreaterThan(
                        TRAINER_ID,
                        SessionStatus.CANCELLED,
                        endTime,
                        startTime
                ))
                .thenReturn(false);
        when(classSessionRepository.save(any(ClassSession.class)))
                .thenAnswer(MockitoSaveHelper.returnsArgument());

        // When
        ClassSession result = classSessionService.create("Boundary class", TRAINER_ID, startTime, durationMinutes, 1);

        // Then
        assertThat(result.getDurationMinutes()).isEqualTo(durationMinutes);
        assertThat(result.getCapacity()).isEqualTo(1);
        assertThat(result.getEndTime()).isEqualTo(endTime);
        verify(classSessionRepository).save(any(ClassSession.class));
        verifyNoMoreInteractions(trainerRepository, classSessionRepository, enrollmentRepository);
    }

    @Test
    void rejectsCreateWhenTrainerDoesNotExistWithoutSaving() {
        // Given
        when(trainerRepository.findById(TRAINER_ID)).thenReturn(Optional.empty());

        // When
        // Then
        assertThatThrownBy(() -> classSessionService.create(
                "No trainer",
                TRAINER_ID,
                NOW.plusSeconds(60),
                VALID_DURATION_MINUTES,
                VALID_CAPACITY
        )).isInstanceOf(EntityNotFoundException.class);

        verify(trainerRepository).findById(TRAINER_ID);
        verify(classSessionRepository, never()).save(any(ClassSession.class));
        verifyNoMoreInteractions(trainerRepository, classSessionRepository, enrollmentRepository);
    }

    @Test
    void updatesScheduledSessionAndExcludesItselfFromOverlapCheck() {
        // Given
        ClassSession existing = session(SessionStatus.SCHEDULED);
        Trainer trainer = trainer();
        Instant newStart = NOW.plus(Duration.ofHours(5));
        Instant newEnd = newStart.plus(Duration.ofMinutes(VALID_DURATION_MINUTES));
        when(classSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(existing));
        when(trainerRepository.findById(TRAINER_ID)).thenReturn(Optional.of(trainer));
        when(enrollmentRepository.countBySessionIdAndStatus(SESSION_ID, EnrollmentStatus.ACTIVE)).thenReturn(2L);
        when(classSessionRepository
                .existsByTrainerIdAndStatusNotAndIdNotAndStartTimeLessThanAndEndTimeGreaterThan(
                        TRAINER_ID,
                        SessionStatus.CANCELLED,
                        SESSION_ID,
                        newEnd,
                        newStart
                ))
                .thenReturn(false);
        when(classSessionRepository.save(any(ClassSession.class)))
                .thenAnswer(MockitoSaveHelper.returnsArgument());

        // When
        ClassSession result = classSessionService.update(
                SESSION_ID,
                "Updated class",
                TRAINER_ID,
                newStart,
                VALID_DURATION_MINUTES,
                VALID_CAPACITY
        );

        // Then
        assertThat(result.getName()).isEqualTo("Updated class");
        assertThat(result.getTrainer()).isSameAs(trainer);
        assertThat(result.getStartTime()).isEqualTo(newStart);
        assertThat(result.getEndTime()).isEqualTo(newEnd);
        assertThat(result.getStatus()).isEqualTo(SessionStatus.SCHEDULED);
        assertThat(result).isNotSameAs(existing);
        assertThat(result.getId()).isEqualTo(SESSION_ID);
        assertThat(result.getVersion()).isEqualTo(existing.getVersion());
        verify(classSessionRepository)
                .existsByTrainerIdAndStatusNotAndIdNotAndStartTimeLessThanAndEndTimeGreaterThan(
                        TRAINER_ID,
                        SessionStatus.CANCELLED,
                        SESSION_ID,
                        newEnd,
                        newStart
                );
        verify(classSessionRepository).save(any(ClassSession.class));
        verifyNoMoreInteractions(classSessionRepository, trainerRepository, enrollmentRepository);
    }

    @Test
    void rejectsUpdateWithCapacityBelowActiveEnrollmentsWithoutChangingSession() {
        // Given
        ClassSession existing = session(SessionStatus.SCHEDULED);
        when(classSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(existing));
        when(trainerRepository.findById(TRAINER_ID)).thenReturn(Optional.of(trainer()));
        when(enrollmentRepository.countBySessionIdAndStatus(SESSION_ID, EnrollmentStatus.ACTIVE)).thenReturn(3L);

        // When
        // Then
        assertThatThrownBy(() -> classSessionService.update(
                SESSION_ID,
                "Updated class",
                TRAINER_ID,
                NOW.minusSeconds(60),
                VALID_DURATION_MINUTES,
                2
        )).isInstanceOf(BusinessRuleViolationException.class);

        assertThat(existing.getName()).isEqualTo("Class");
        assertThat(existing.getStatus()).isEqualTo(SessionStatus.SCHEDULED);
        verify(classSessionRepository, never())
                .existsByTrainerIdAndStatusNotAndIdNotAndStartTimeLessThanAndEndTimeGreaterThan(
                        any(),
                        any(),
                        any(),
                        any(),
                        any()
                );
        verify(classSessionRepository, never()).save(any(ClassSession.class));
        verify(classSessionRepository).findById(SESSION_ID);
        verify(trainerRepository).findById(TRAINER_ID);
        verify(enrollmentRepository).countBySessionIdAndStatus(SESSION_ID, EnrollmentStatus.ACTIVE);
        verifyNoMoreInteractions(classSessionRepository, trainerRepository, enrollmentRepository);
    }

    @ParameterizedTest
    @EnumSource(value = SessionStatus.class, names = {"COMPLETED", "CANCELLED"})
    void rejectsUpdateWhenSessionIsNotScheduledWithoutFurtherWork(SessionStatus status) {
        // Given
        ClassSession existing = session(status);
        when(classSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(existing));

        // When
        // Then
        assertThatThrownBy(() -> classSessionService.update(
                SESSION_ID,
                "Updated class",
                TRAINER_ID,
                NOW.plusSeconds(60),
                VALID_DURATION_MINUTES,
                VALID_CAPACITY
        )).isInstanceOf(InvalidStateTransitionException.class);

        verify(classSessionRepository).findById(SESSION_ID);
        verifyNoMoreInteractions(classSessionRepository, trainerRepository, enrollmentRepository);
    }

    @ParameterizedTest
    @EnumSource(SessionStatus.class)
    void completionTransitionMatrixOnlyAllowsScheduled(SessionStatus status) {
        // Given
        ClassSession existing = session(status);
        when(classSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(existing));

        if (status == SessionStatus.SCHEDULED) {
            when(classSessionRepository.save(any(ClassSession.class)))
                    .thenAnswer(MockitoSaveHelper.returnsArgument());
            // When
            // Then
            assertThat(classSessionService.complete(SESSION_ID).getStatus()).isEqualTo(SessionStatus.COMPLETED);
            verify(classSessionRepository).save(any(ClassSession.class));
        } else {
            assertThatThrownBy(() -> classSessionService.complete(SESSION_ID))
                    .isInstanceOf(InvalidStateTransitionException.class);
            assertThat(existing.getStatus()).isEqualTo(status);
        }

        verify(classSessionRepository).findById(SESSION_ID);
        verifyNoMoreInteractions(classSessionRepository, trainerRepository, enrollmentRepository);
    }

    @ParameterizedTest
    @EnumSource(SessionStatus.class)
    void cancellationTransitionMatrixOnlyAllowsScheduled(SessionStatus status) {
        // Given
        ClassSession existing = session(status);
        when(classSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(existing));
        if (status == SessionStatus.SCHEDULED) {
            when(enrollmentRepository.findAllBySessionId(SESSION_ID)).thenReturn(List.of());
        }

        if (status == SessionStatus.SCHEDULED) {
            when(classSessionRepository.save(any(ClassSession.class)))
                    .thenAnswer(MockitoSaveHelper.returnsArgument());
            // When
            // Then
            assertThat(classSessionService.cancel(SESSION_ID).getStatus()).isEqualTo(SessionStatus.CANCELLED);
            verify(enrollmentRepository).findAllBySessionId(SESSION_ID);
            verify(enrollmentRepository).saveAll(anyList());
            verify(classSessionRepository).save(any(ClassSession.class));
        } else {
            assertThatThrownBy(() -> classSessionService.cancel(SESSION_ID))
                    .isInstanceOf(InvalidStateTransitionException.class);
            assertThat(existing.getStatus()).isEqualTo(status);
        }

        verify(classSessionRepository).findById(SESSION_ID);
        verifyNoMoreInteractions(classSessionRepository, trainerRepository, enrollmentRepository);
    }

    @Test
    void cancelMovesEveryActiveEnrollmentToCancelled() {
        // Given
        ClassSession existing = session(SessionStatus.SCHEDULED);
        Enrollment activeOne = activeEnrollment(existing, MEMBER_ID, "one");
        Enrollment activeTwo = activeEnrollment(existing, SECOND_MEMBER_ID, "two");
        reset(classSessionRepository, trainerRepository, enrollmentRepository, memberRepository);
        when(classSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(existing));
        when(enrollmentRepository.findAllBySessionId(SESSION_ID)).thenReturn(List.of(activeOne, activeTwo));
        when(classSessionRepository.save(any(ClassSession.class)))
                .thenAnswer(MockitoSaveHelper.returnsArgument());
        when(enrollmentRepository.saveAll(anyList())).thenAnswer(MockitoSaveHelper.returnsArgument());

        // When
        ClassSession cancelled = classSessionService.cancel(SESSION_ID);

        // Then
        assertThat(cancelled.getStatus()).isEqualTo(SessionStatus.CANCELLED);
        assertThat(existing.getStatus()).isEqualTo(SessionStatus.SCHEDULED);
        assertThat(activeOne.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        assertThat(activeTwo.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        ArgumentCaptor<List<Enrollment>> captor = ArgumentCaptor.forClass(List.class);
        verify(classSessionRepository).findById(SESSION_ID);
        verify(classSessionRepository).save(any(ClassSession.class));
        verify(enrollmentRepository).findAllBySessionId(SESSION_ID);
        verify(enrollmentRepository).saveAll(captor.capture());
        assertThat(captor.getValue())
                .hasSize(2)
                .allMatch(enrollment -> enrollment.getStatus() == EnrollmentStatus.CANCELLED)
                .noneMatch(enrollment -> enrollment == activeOne)
                .noneMatch(enrollment -> enrollment == activeTwo);
        verifyNoMoreInteractions(classSessionRepository, trainerRepository, enrollmentRepository, memberRepository);
    }

    @Test
    void preventsSessionDeleteWhenAnyEnrollmentExists() {
        // Given
        ClassSession existing = session(SessionStatus.CANCELLED);
        when(classSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(existing));
        when(enrollmentRepository.existsBySessionId(SESSION_ID)).thenReturn(true);

        // When
        // Then
        assertThatThrownBy(() -> classSessionService.delete(SESSION_ID))
                .isInstanceOf(BusinessRuleViolationException.class);

        verify(classSessionRepository).findById(SESSION_ID);
        verify(enrollmentRepository).existsBySessionId(SESSION_ID);
        verify(classSessionRepository, never()).delete(any(ClassSession.class));
        verifyNoMoreInteractions(classSessionRepository, trainerRepository, enrollmentRepository);
    }

    @Test
    void deletesSessionWhenNoEnrollmentsExist() {
        // Given
        ClassSession existing = session(SessionStatus.COMPLETED);
        when(classSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(existing));
        when(enrollmentRepository.existsBySessionId(SESSION_ID)).thenReturn(false);

        // When
        classSessionService.delete(SESSION_ID);

        // Then
        verify(classSessionRepository).findById(SESSION_ID);
        verify(enrollmentRepository).existsBySessionId(SESSION_ID);
        verify(classSessionRepository).delete(existing);
        verifyNoMoreInteractions(classSessionRepository, trainerRepository, enrollmentRepository);
    }

    private Trainer trainer() {
        return new Trainer(TRAINER_ID, "Trainer", "trainer@example.com", null, 0L);
    }

    private ClassSession session(SessionStatus status) {
        Trainer trainer = trainer();
        Instant startTime = NOW.plus(Duration.ofHours(3));
        Instant endTime = startTime.plus(Duration.ofMinutes(VALID_DURATION_MINUTES));
        when(trainerRepository.findById(TRAINER_ID)).thenReturn(Optional.of(trainer));
        when(classSessionRepository
                .existsByTrainerIdAndStatusNotAndStartTimeLessThanAndEndTimeGreaterThan(
                        TRAINER_ID,
                        SessionStatus.CANCELLED,
                        endTime,
                        startTime
                ))
                .thenReturn(false);
        assignIdOnSave();
        ClassSession session = classSessionService.create(
                "Class",
                TRAINER_ID,
                startTime,
                VALID_DURATION_MINUTES,
                VALID_CAPACITY
        );

        when(classSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(session));
        if (status == SessionStatus.COMPLETED) {
            session = classSessionService.complete(SESSION_ID);
        } else if (status == SessionStatus.CANCELLED) {
            when(enrollmentRepository.findAllBySessionId(SESSION_ID)).thenReturn(List.of());
            session = classSessionService.cancel(SESSION_ID);
        }

        reset(classSessionRepository, trainerRepository, enrollmentRepository, memberRepository);
        when(classSessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(session));
        return session;
    }

    private Enrollment activeEnrollment(ClassSession session, UUID memberId, String name) {
        Member member = new Member(
                memberId,
                "Member " + name,
                name + "@example.com",
                null,
                0L
        );
        when(classSessionRepository.findByIdForEnroll(SESSION_ID)).thenReturn(Optional.of(session));
        when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));
        when(enrollmentRepository.existsBySessionIdAndMemberId(SESSION_ID, memberId)).thenReturn(false);
        when(enrollmentRepository.countBySessionIdAndStatus(SESSION_ID, EnrollmentStatus.ACTIVE)).thenReturn(0L, 1L);
        when(enrollmentRepository.save(any(Enrollment.class)))
                .thenAnswer(MockitoSaveHelper.returnsArgument());
        return new EnrollmentService(
                classSessionRepository,
                enrollmentRepository,
                memberRepository,
                FIXED_CLOCK
        ).enroll(SESSION_ID, memberId);
    }

    private void assignIdOnSave() {
        when(classSessionRepository.save(any(ClassSession.class)))
                .thenAnswer(invocation -> {
                    ClassSession created = invocation.getArgument(0);
                    return new ClassSession(
                            SESSION_ID,
                            created.getName(),
                            created.getTrainer(),
                            created.getStartTime(),
                            created.getDurationMinutes(),
                            created.getEndTime(),
                            created.getCapacity(),
                            created.getStatus(),
                            created.getVersion()
                    );
                });
    }

}