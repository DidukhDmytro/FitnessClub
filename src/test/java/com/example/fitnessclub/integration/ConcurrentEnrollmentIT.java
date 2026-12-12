package com.example.fitnessclub.integration;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.example.fitnessclub.domain.ClassSession;
import com.example.fitnessclub.domain.Trainer;
import com.example.fitnessclub.domain.enumerate.EnrollmentStatus;
import com.example.fitnessclub.exception.BusinessRuleViolationException;
import com.example.fitnessclub.exception.ServiceMessages;
import com.example.fitnessclub.repository.EnrollmentRepository;
import com.example.fitnessclub.service.ClassSessionService;
import com.example.fitnessclub.service.EnrollmentService;
import com.example.fitnessclub.service.MemberService;
import com.example.fitnessclub.service.TrainerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;

class ConcurrentEnrollmentIT extends IntegrationTest {

    private static final Instant FIRST_SESSION_START = Instant.parse("2026-03-20T10:00:00Z");
    private static final int RACE_ITERATIONS = 20;
    private static final int SESSION_CAPACITY = 1;
    private static final int SESSION_DURATION_MINUTES = 60;
    private static final Duration TASK_TIMEOUT = Duration.ofSeconds(10);

    @Autowired
    private TrainerService trainerService;
    @Autowired
    private MemberService memberService;
    @Autowired
    private ClassSessionService classSessionService;
    @Autowired
    private EnrollmentService enrollmentService;
    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Test
    void concurrentEnrollmentsNeverExceedSessionCapacity() throws Exception {
        // Given
        Trainer trainer = createTrainer();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            for (int iteration = 0; iteration < RACE_ITERATIONS; iteration++) {
                var firstMember = createMember();
                var secondMember = createMember();
                // When
                ClassSession session = classSessionService.create(
                        "Concurrent session " + UUID.randomUUID(),
                        trainer.getId(),
                        FIRST_SESSION_START.plus(Duration.ofDays(iteration)),
                        SESSION_DURATION_MINUTES,
                        SESSION_CAPACITY
                );
                CountDownLatch ready = new CountDownLatch(2);
                CountDownLatch start = new CountDownLatch(1);

                Future<RuntimeException> firstAttempt = executor.submit(
                        () -> enrollAfterStart(session.getId(), firstMember.getId(), ready, start)
                );
                Future<RuntimeException> secondAttempt = executor.submit(
                        () -> enrollAfterStart(session.getId(), secondMember.getId(), ready, start)
                );

                // Then
                assertThat(ready.await(TASK_TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();
                start.countDown();
                RuntimeException firstFailure = firstAttempt.get(TASK_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
                RuntimeException secondFailure = secondAttempt.get(TASK_TIMEOUT.toSeconds(), TimeUnit.SECONDS);

                assertThat(firstFailure == null).isNotEqualTo(secondFailure == null);
                RuntimeException failure = firstFailure == null ? secondFailure : firstFailure;
                assertThat(failure).isInstanceOfAny(
                        OptimisticLockingFailureException.class,
                        BusinessRuleViolationException.class
                );
                if (failure instanceof BusinessRuleViolationException) {
                    assertThat(failure).hasMessage(ServiceMessages.SESSION_FULL);
                }
                assertThat(enrollmentRepository.countBySessionIdAndStatus(
                        session.getId(),
                        EnrollmentStatus.ACTIVE
                )).isEqualTo(SESSION_CAPACITY);
            }
        } finally {
            executor.shutdownNow();
        }
    }

    private RuntimeException enrollAfterStart(
            UUID sessionId,
            UUID memberId,
            CountDownLatch ready,
            CountDownLatch start
    ) throws InterruptedException {
        ready.countDown();
        start.await();
        try {
            enrollmentService.enroll(sessionId, memberId);
            return null;
        } catch (RuntimeException exception) {
            return exception;
        }
    }

    private Trainer createTrainer() {
        String identity = UUID.randomUUID().toString();
        return trainerService.create("Trainer " + identity, identity + "@example.com", null);
    }

    private com.example.fitnessclub.domain.Member createMember() {
        String identity = UUID.randomUUID().toString();
        return memberService.create("Member " + identity, identity + "@example.com", null);
    }
}