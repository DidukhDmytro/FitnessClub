package com.example.fitnessclub.integration;

import java.time.Instant;
import java.util.UUID;

import com.example.fitnessclub.domain.ClassSession;
import com.example.fitnessclub.domain.Trainer;
import com.example.fitnessclub.domain.enumerate.SessionStatus;
import com.example.fitnessclub.repository.ClassSessionRepository;
import com.example.fitnessclub.service.ClassSessionService;
import com.example.fitnessclub.service.TrainerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClassSessionOptimisticLockIT extends IntegrationTest {

    private static final Instant SESSION_START = Instant.parse("2026-03-20T10:00:00Z");
    private static final int CAPACITY = 3;
    private static final int DURATION_MINUTES = 60;

    @Autowired
    private TrainerService trainerService;
    @Autowired
    private ClassSessionService classSessionService;
    @Autowired
    private ClassSessionRepository classSessionRepository;

    @Test
    void staleClassSessionUpdateFailsOptimisticLockAndKeepsWinner() {
        // Given
        String identity = UUID.randomUUID().toString();
        // When
        Trainer trainer = trainerService.create("Trainer " + identity, identity + "@example.com", null);
        ClassSession created = classSessionService.create(
                "Original " + identity,
                trainer.getId(),
                SESSION_START,
                DURATION_MINUTES,
                CAPACITY
        );
        ClassSession firstRead = classSessionRepository.findById(created.getId()).orElseThrow();
        ClassSession staleRead = classSessionRepository.findById(created.getId()).orElseThrow();
        long originalVersion = firstRead.getVersion();

        ClassSession winningUpdate = new ClassSession(
                firstRead.getId(),
                "Winning update",
                firstRead.getTrainer(),
                firstRead.getStartTime(),
                firstRead.getDurationMinutes(),
                firstRead.getEndTime(),
                firstRead.getCapacity(),
                firstRead.getStatus(),
                firstRead.getVersion()
        );
        classSessionRepository.saveAndFlush(winningUpdate);
        ClassSession staleUpdate = new ClassSession(
                staleRead.getId(),
                "Stale update",
                staleRead.getTrainer(),
                staleRead.getStartTime(),
                staleRead.getDurationMinutes(),
                staleRead.getEndTime(),
                staleRead.getCapacity(),
                staleRead.getStatus(),
                staleRead.getVersion()
        );

        // Then
        assertThatThrownBy(() -> classSessionRepository.saveAndFlush(staleUpdate))
                .isInstanceOf(OptimisticLockingFailureException.class);

        ClassSession persisted = classSessionRepository.findById(created.getId()).orElseThrow();
        assertThat(persisted.getName()).isEqualTo("Winning update");
        assertThat(persisted.getVersion()).isGreaterThan(originalVersion);
        assertThat(persisted.getStatus()).isEqualTo(SessionStatus.SCHEDULED);
    }
}