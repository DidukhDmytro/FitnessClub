package com.example.fitnessclub.integration;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import com.example.fitnessclub.domain.ClassSession;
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
        String email = trainerEmail("trainer");
        trainerRepository.saveAndFlush(trainerWithEmail(email));

        assertThatThrownBy(() -> trainerRepository.saveAndFlush(trainerWithEmail(email)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void memberEmailMustBeUnique() {
        String email = memberEmail("member");
        memberRepository.saveAndFlush(memberWithEmail(email));

        assertThatThrownBy(() -> memberRepository.saveAndFlush(memberWithEmail(email)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void enrollmentSessionAndMemberPairMustBeUnique() {
        Trainer trainer = trainerRepository.saveAndFlush(trainer("unique-enrollment"));
        Member member = memberRepository.saveAndFlush(member("unique-enrollment"));
        ClassSession session = persistSession(trainer, SESSION_START, SESSION_END, 2, SessionStatus.SCHEDULED);
        insertEnrollment(session.getId(), member.getId(), EnrollmentStatus.ACTIVE);

        assertThatThrownBy(() -> insertEnrollment(session.getId(), member.getId(), EnrollmentStatus.CANCELLED))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void classSessionTrainerForeignKeyIsEnforced() {
        UUID missingTrainerId = UUID.randomUUID();
        assertThatThrownBy(() -> insertSession(
                UUID.randomUUID(),
                missingTrainerId,
                SESSION_START,
                SESSION_END,
                60,
                2,
                SessionStatus.SCHEDULED.name()
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void enrollmentSessionAndMemberForeignKeysAreEnforced() {
        Trainer trainer = trainerRepository.saveAndFlush(trainer("enrollment-fk"));
        ClassSession session = persistSession(trainer, SESSION_START, SESSION_END, 2, SessionStatus.SCHEDULED);

        assertThatThrownBy(() -> insertEnrollment(session.getId(), UUID.randomUUID(), EnrollmentStatus.ACTIVE))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sessionCapacityCheckConstraintIsEnforced() {
        Trainer trainer = trainerRepository.saveAndFlush(trainer("capacity-check"));

        assertThatThrownBy(() -> insertSession(
                UUID.randomUUID(),
                trainer.getId(),
                SESSION_START,
                SESSION_END,
                60,
                0,
                SessionStatus.SCHEDULED.name()
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sessionDurationCheckConstraintIsEnforced() {
        Trainer trainer = trainerRepository.saveAndFlush(trainer("duration-check"));

        assertThatThrownBy(() -> insertSession(
                UUID.randomUUID(),
                trainer.getId(),
                SESSION_START,
                SESSION_END,
                14,
                2,
                SessionStatus.SCHEDULED.name()
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sessionStatusCheckConstraintIsEnforced() {
        Trainer trainer = trainerRepository.saveAndFlush(trainer("status-check"));

        assertThatThrownBy(() -> insertSession(
                UUID.randomUUID(),
                trainer.getId(),
                SESSION_START,
                SESSION_END,
                60,
                2,
                "INVALID"
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void exclusionConstraintRejectsOverlappingNonCancelledSessionForSameTrainer() {
        Trainer trainer = trainerRepository.saveAndFlush(trainer("overlap"));
        persistSession(trainer, SESSION_START, SESSION_END, 8, SessionStatus.SCHEDULED);

        assertThatThrownBy(() -> insertSession(
                UUID.randomUUID(),
                trainer.getId(),
                SESSION_START.plusSeconds(30 * 60),
                SESSION_END.plusSeconds(30 * 60),
                60,
                8,
                SessionStatus.SCHEDULED.name()
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void exclusionConstraintAllowsBackToBackOtherTrainerAndCancelledSessions() {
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

        assertThat(classSessionRepository.findAllById(List.of(
                backToBack.getId(),
                otherTrainerOverlap.getId(),
                cancelledOverlap.getId()
        ))).hasSize(3);
    }

    @Test
    void overlapCountAndTrainerWorkloadQueriesReturnExpectedRows() {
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
        insertEnrollment(scheduled.getId(), firstMember.getId(), EnrollmentStatus.ACTIVE);
        insertEnrollment(completed.getId(), secondMember.getId(), EnrollmentStatus.ACTIVE);
        insertEnrollment(completed.getId(), cancelledMember.getId(), EnrollmentStatus.ACTIVE);
        entityManager.flush();
        entityManager.clear();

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

    private void insertSession(
            UUID sessionId,
            UUID trainerId,
            Instant startTime,
            Instant endTime,
            int durationMinutes,
            int capacity,
            String status
    ) {
        jdbcTemplate.update("""
                INSERT INTO class_sessions
                    (id, name, trainer_id, start_time, duration_minutes, end_time, capacity, status, version)
                VALUES (?, 'DB test', ?, ?, ?, ?, ?, ?, 0)
                """,
                sessionId,
                trainerId,
                offsetDateTime(startTime),
                durationMinutes,
                offsetDateTime(endTime),
                capacity,
                status
        );
    }

    private ClassSession persistSession(
            Trainer trainer,
            Instant startTime,
            Instant endTime,
            int capacity,
            SessionStatus status
    ) {
        UUID sessionId = UUID.randomUUID();
        insertSession(sessionId, trainer.getId(), startTime, endTime, 60, capacity, status.name());
        return classSessionRepository.findById(sessionId).orElseThrow();
    }

    private void insertEnrollment(UUID sessionId, UUID memberId, EnrollmentStatus status) {
        jdbcTemplate.update("""
                INSERT INTO enrollments (id, session_id, member_id, status, enrolled_at)
                VALUES (?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                sessionId,
                memberId,
                status.name(),
                offsetDateTime(SESSION_START)
        );
    }

    private OffsetDateTime offsetDateTime(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private Trainer trainer(String prefix) {
        return trainerWithEmail(trainerEmail(prefix));
    }

    private Trainer trainerWithEmail(String email) {
        Trainer trainer = new Trainer();
        trainer.setFullName("Test trainer");
        trainer.setEmail(email);
        return trainer;
    }

    private Member member(String prefix) {
        return memberWithEmail(memberEmail(prefix));
    }

    private Member memberWithEmail(String email) {
        Member member = new Member();
        member.setFullName("Test member");
        member.setEmail(email);
        return member;
    }

    private String trainerEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.com";
    }

    private String memberEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.com";
    }
}
