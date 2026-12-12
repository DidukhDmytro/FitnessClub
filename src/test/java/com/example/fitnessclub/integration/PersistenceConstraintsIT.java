package com.example.fitnessclub.integration;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import com.example.fitnessclub.domain.ClassSession;
import com.example.fitnessclub.domain.Enrollment;
import com.example.fitnessclub.domain.Member;
import com.example.fitnessclub.domain.Trainer;
import com.example.fitnessclub.domain.enumerate.EnrollmentStatus;
import com.example.fitnessclub.domain.enumerate.SessionStatus;
import com.example.fitnessclub.repository.ClassSessionRepository;
import com.example.fitnessclub.repository.EnrollmentRepository;
import com.example.fitnessclub.repository.MemberRepository;
import com.example.fitnessclub.repository.TrainerRepository;
import com.example.fitnessclub.repository.TrainerWorkloadProjection;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.context.annotation.Import;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgreSqlTestContainerConfiguration.class)
@Sql(scripts = "/integration/cleanup.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
class PersistenceConstraintsIT {

    private static final Instant SESSION_START = Instant.parse("2026-04-01T10:00:00Z");
    private static final Instant SESSION_END = Instant.parse("2026-04-01T11:00:00Z");

    @Autowired
    private TrainerRepository trainerRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private ClassSessionRepository classSessionRepository;
    @Autowired
    private EnrollmentRepository enrollmentRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void trainerEmailMustBeUnique() {
        // Given
        String email = trainerEmail("trainer");
        trainerRepository.saveAndFlush(trainerWithEmail(email));

        // When
        // Then
        assertThatThrownBy(() -> trainerRepository.saveAndFlush(trainerWithEmail(email)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void memberEmailMustBeUnique() {
        // Given
        String email = memberEmail("member");
        memberRepository.saveAndFlush(memberWithEmail(email));

        // When
        // Then
        assertThatThrownBy(() -> memberRepository.saveAndFlush(memberWithEmail(email)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void enrollmentSessionAndMemberPairMustBeUnique() {
        // Given
        Trainer trainer = trainerRepository.saveAndFlush(trainer("unique-enrollment"));
        Member member = memberRepository.saveAndFlush(member("unique-enrollment"));
        ClassSession session = persistSession(trainer, SESSION_START, SESSION_END, 2, SessionStatus.SCHEDULED);
        persistEnrollment(session, member, EnrollmentStatus.ACTIVE);

        // When
        // Then
        assertThatThrownBy(() -> persistEnrollment(session, member, EnrollmentStatus.CANCELLED))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void classSessionTrainerForeignKeyIsEnforced() {
        // Given
        UUID missingTrainerId = UUID.randomUUID();
        Trainer missingTrainer = trainerRepository.getReferenceById(missingTrainerId);
        // When
        // Then
        assertThatThrownBy(() -> persistSession(
                missingTrainer,
                SESSION_START,
                SESSION_END,
                2,
                SessionStatus.SCHEDULED
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void enrollmentSessionAndMemberForeignKeysAreEnforced() {
        // Given
        Trainer trainer = trainerRepository.saveAndFlush(trainer("enrollment-fk"));
        ClassSession session = persistSession(trainer, SESSION_START, SESSION_END, 2, SessionStatus.SCHEDULED);

        Member missingMember = memberRepository.getReferenceById(UUID.randomUUID());
        // When
        // Then
        assertThatThrownBy(() -> persistEnrollment(session, missingMember, EnrollmentStatus.ACTIVE))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sessionCapacityCheckConstraintIsEnforced() {
        // Given
        Trainer trainer = trainerRepository.saveAndFlush(trainer("capacity-check"));

        // When
        // Then
        assertThatThrownBy(() -> persistSession(
                trainer,
                SESSION_START,
                SESSION_END,
                0,
                SessionStatus.SCHEDULED
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sessionDurationCheckConstraintIsEnforced() {
        // Given
        Trainer trainer = trainerRepository.saveAndFlush(trainer("duration-check"));

        // When
        // Then
        assertThatThrownBy(() -> persistSessionWithDuration(
                trainer,
                SESSION_START,
                SESSION_START.plusSeconds(14 * 60),
                14,
                2,
                SessionStatus.SCHEDULED
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sessionStatusCheckConstraintIsEnforced() {
        // Given
        Trainer trainer = trainerRepository.saveAndFlush(trainer("status-check"));

        // When
        // Then
        assertThatThrownBy(() -> insertSessionWithInvalidStatus(trainer.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void exclusionConstraintRejectsOverlappingNonCancelledSessionForSameTrainer() {
        // Given
        Trainer trainer = trainerRepository.saveAndFlush(trainer("overlap"));
        persistSession(trainer, SESSION_START, SESSION_END, 8, SessionStatus.SCHEDULED);

        // When
        // Then
        assertThatThrownBy(() -> persistSession(
                trainer,
                SESSION_START.plusSeconds(30 * 60),
                SESSION_END.plusSeconds(30 * 60),
                8,
                SessionStatus.SCHEDULED
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void exclusionConstraintAllowsBackToBackOtherTrainerAndCancelledSessions() {
        // Given
        // When
        Trainer trainer = trainerRepository.saveAndFlush(trainer("allowed-a"));
        Trainer otherTrainer = trainerRepository.saveAndFlush(trainer("allowed-b"));
        persistSession(trainer, SESSION_START, SESSION_END, 8, SessionStatus.SCHEDULED);

        ClassSession backToBack = persistSession(
                trainer,
                SESSION_END,
                SESSION_END.plusSeconds(60 * 60),
                8,
                SessionStatus.SCHEDULED
        );
        ClassSession otherTrainerOverlap = persistSession(
                otherTrainer,
                SESSION_START,
                SESSION_END,
                8,
                SessionStatus.SCHEDULED
        );
        ClassSession cancelledOverlap = persistSession(
                trainer,
                SESSION_START.plusSeconds(15 * 60),
                SESSION_END.plusSeconds(15 * 60),
                8,
                SessionStatus.CANCELLED
        );

        // Then
        assertThat(classSessionRepository.findAllById(List.of(
                backToBack.getId(),
                otherTrainerOverlap.getId(),
                cancelledOverlap.getId()
        ))).hasSize(3);
    }

    @Test
    void overlapCountAndTrainerWorkloadQueriesReturnExpectedRows() {
        // Given
        // When
        Trainer trainer = trainerRepository.saveAndFlush(trainer("aggregation"));
        Member firstMember = memberRepository.saveAndFlush(member("aggregation-one"));
        Member secondMember = memberRepository.saveAndFlush(member("aggregation-two"));
        Member cancelledMember = memberRepository.saveAndFlush(member("aggregation-three"));
        ClassSession scheduled = persistSession(trainer, SESSION_START, SESSION_END, 2, SessionStatus.SCHEDULED);
        ClassSession completed = persistSession(
                trainer,
                SESSION_END.plusSeconds(60 * 60),
                SESSION_END.plusSeconds(2 * 60 * 60),
                4,
                SessionStatus.COMPLETED
        );
        persistEnrollment(scheduled, firstMember, EnrollmentStatus.ACTIVE);
        persistEnrollment(completed, secondMember, EnrollmentStatus.ACTIVE);
        persistEnrollment(completed, cancelledMember, EnrollmentStatus.ACTIVE);
        entityManager.flush();
        entityManager.clear();

        // Then
        assertThat(classSessionRepository
                .existsByTrainerIdAndStatusNotAndStartTimeLessThanAndEndTimeGreaterThan(
                        trainer.getId(),
                        SessionStatus.CANCELLED,
                        SESSION_END.plusSeconds(30 * 60),
                        SESSION_START.plusSeconds(30 * 60)
                )).isTrue();
        assertThat(classSessionRepository
                .existsByTrainerIdAndStatusNotAndStartTimeLessThanAndEndTimeGreaterThan(
                        trainer.getId(),
                        SessionStatus.CANCELLED,
                        SESSION_END.plusSeconds(60 * 60),
                        SESSION_END
                )).isFalse();
        assertThat(enrollmentRepository.countBySessionIdAndStatus(scheduled.getId(), EnrollmentStatus.ACTIVE))
                .isEqualTo(1);

        List<TrainerWorkloadProjection> rows = trainerRepository.findTrainerWorkload(
                SESSION_START.minusSeconds(1),
                SESSION_END.plusSeconds(3 * 60 * 60)
        );
        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().getTrainerId()).isEqualTo(trainer.getId());
        assertThat(rows.getFirst().getSessionsTotal()).isEqualTo(2);
        assertThat(rows.getFirst().getScheduled()).isEqualTo(1);
        assertThat(rows.getFirst().getCompleted()).isEqualTo(1);
        assertThat(rows.getFirst().getCancelled()).isZero();
        assertThat(rows.getFirst().getTotalEnrolled()).isEqualTo(3);
        assertThat(rows.getFirst().getAverageFillRate()).isEqualByComparingTo("0.50");
    }

    private ClassSession persistSession(
            Trainer trainer,
            Instant startTime,
            Instant endTime,
            int capacity,
            SessionStatus status
    ) {
        return persistSessionWithDuration(trainer, startTime, endTime, 60, capacity, status);
    }

    private ClassSession persistSessionWithDuration(
            Trainer trainer,
            Instant startTime,
            Instant endTime,
            int durationMinutes,
            int capacity,
            SessionStatus status
    ) {
        ClassSession session = new ClassSession(
                "DB test",
                trainer,
                startTime,
                durationMinutes,
                endTime,
                capacity,
                status
        );
        return classSessionRepository.saveAndFlush(session);
    }

    private void persistEnrollment(
            ClassSession session,
            Member member,
            EnrollmentStatus status
    ) {
        Enrollment enrollment = new Enrollment(
                session,
                member,
                status,
                SESSION_START
        );
        enrollmentRepository.saveAndFlush(enrollment);
    }

    private void insertSessionWithInvalidStatus(UUID trainerId) {
        jdbcTemplate.update("""
                INSERT INTO class_sessions
                    (id, name, trainer_id, start_time, duration_minutes, end_time, capacity, status, version)
                VALUES (?, 'DB test', ?, ?, 60, ?, 2, 'INVALID', 0)
                """,
                UUID.randomUUID(),
                trainerId,
                OffsetDateTime.ofInstant(SESSION_START, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(SESSION_END, ZoneOffset.UTC)
        );
    }

    private Trainer trainer(String prefix) {
        return trainerWithEmail(trainerEmail(prefix));
    }

    private Trainer trainerWithEmail(String email) {
        return new Trainer("Test trainer", email, null);
    }

    private Member member(String prefix) {
        return memberWithEmail(memberEmail(prefix));
    }

    private Member memberWithEmail(String email) {
        return new Member("Test member", email, null);
    }

    private String trainerEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.com";
    }

    private String memberEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.com";
    }
}