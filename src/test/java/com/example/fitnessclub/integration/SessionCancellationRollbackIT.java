package com.example.fitnessclub.integration;

import java.time.Instant;
import java.util.UUID;

import com.example.fitnessclub.domain.ClassSession;
import com.example.fitnessclub.domain.Trainer;
import com.example.fitnessclub.domain.enumerate.EnrollmentStatus;
import com.example.fitnessclub.domain.enumerate.SessionStatus;
import com.example.fitnessclub.repository.ClassSessionRepository;
import com.example.fitnessclub.repository.EnrollmentRepository;
import com.example.fitnessclub.service.ClassSessionService;
import com.example.fitnessclub.service.EnrollmentService;
import com.example.fitnessclub.service.MemberService;
import com.example.fitnessclub.service.TrainerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;

class SessionCancellationRollbackIT extends IntegrationTest {

    private static final Instant SESSION_START = Instant.parse("2026-03-10T10:00:00Z");
    private static final int CAPACITY = 1;
    private static final int DURATION_MINUTES = 60;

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
    @MockitoSpyBean
    private EnrollmentRepository enrollmentRepository;

    @Test
    void rollsBackSessionAndEnrollmentChangesWhenCancellationFailsMidTransaction() {
        // Given
        String identity = UUID.randomUUID().toString();
        // When
        Trainer trainer = trainerService.create("Trainer " + identity, identity + "@example.com", null);
        var member = memberService.create("Member " + identity, "member-" + identity + "@example.com", null);
        ClassSession session = classSessionService.create(
                "Rollback session " + identity,
                trainer.getId(),
                SESSION_START,
                DURATION_MINUTES,
                CAPACITY
        );
        enrollmentService.enroll(session.getId(), member.getId());
        doThrow(new IllegalStateException("Injected repository failure"))
                .when(enrollmentRepository)
                .findAllBySessionId(session.getId());

        // Then
        assertThatThrownBy(() -> classSessionService.cancel(session.getId()))
                .isInstanceOf(IllegalStateException.class);

        assertThat(classSessionRepository.findById(session.getId()))
                .get()
                .extracting(ClassSession::getStatus)
                .isEqualTo(SessionStatus.SCHEDULED);
        assertThat(enrollmentRepository.countBySessionIdAndStatus(session.getId(), EnrollmentStatus.ACTIVE))
                .isEqualTo(1);
    }
}