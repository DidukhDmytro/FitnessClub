package com.example.fitnessclub.integration;

import java.time.Instant;

import com.example.fitnessclub.repository.TrainerRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class ApplicationContextIT extends IntegrationTest {

    @Autowired
    private TrainerRepository trainerRepository;

    @Test
    void applicationContextLoads() {
    }

    @Test
    void trainerWorkloadQueryRunsAgainstMigratedSchema() {
        assertThat(trainerRepository.findTrainerWorkload(
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-02-01T00:00:00Z")
        )).isEmpty();
    }
}
