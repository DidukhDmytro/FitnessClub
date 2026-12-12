package com.example.fitnessclub.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import com.example.fitnessclub.config.ReportProperties;
import com.example.fitnessclub.repository.TrainerRepository;
import com.example.fitnessclub.repository.TrainerWorkloadProjection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrainerWorkloadReportCalculatorTest {

    private static final UUID TRAINER_ID = UUID.fromString("99999999-9999-9999-9999-999999999999");
    private static final LocalDate FROM = LocalDate.of(2026, 3, 8);
    private static final LocalDate TO = LocalDate.of(2026, 3, 8);
    private static final ZoneId APP_ZONE = ZoneId.of("America/New_York");
    private static final Instant EXPECTED_START = Instant.parse("2026-03-08T05:00:00Z");
    private static final Instant EXPECTED_END = Instant.parse("2026-03-09T04:00:00Z");

    @Mock
    private TrainerRepository trainerRepository;
    @Mock
    private TrainerWorkloadProjection projection;

    private TrainerWorkloadReportCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new TrainerWorkloadReportCalculator(
                trainerRepository,
                APP_ZONE,
                new ReportProperties(Duration.ZERO, new ReportProperties.ExecutorProperties(2, 4, 50))
        );
    }

    @Test
    void calculatesLocalDateRangeUsingExclusiveEndAndMapsProjection() {
        BigDecimal fillRate = new BigDecimal("0.67");
        when(trainerRepository.findTrainerWorkload(EXPECTED_START, EXPECTED_END)).thenReturn(List.of(projection));
        when(projection.getTrainerId()).thenReturn(TRAINER_ID);
        when(projection.getTrainerName()).thenReturn("Trainer One");
        when(projection.getSessionsTotal()).thenReturn(3L);
        when(projection.getScheduled()).thenReturn(1L);
        when(projection.getCompleted()).thenReturn(1L);
        when(projection.getCancelled()).thenReturn(1L);
        when(projection.getTotalEnrolled()).thenReturn(12L);
        when(projection.getAverageFillRate()).thenReturn(fillRate);

        List<TrainerWorkloadRow> rows = calculator.calculate(FROM, TO);

        assertThat(rows).containsExactly(new TrainerWorkloadRow(
                TRAINER_ID,
                "Trainer One",
                3,
                1,
                1,
                1,
                12,
                fillRate
        ));
        verify(trainerRepository).findTrainerWorkload(EXPECTED_START, EXPECTED_END);
        verify(projection).getTrainerId();
        verify(projection).getTrainerName();
        verify(projection).getSessionsTotal();
        verify(projection).getScheduled();
        verify(projection).getCompleted();
        verify(projection).getCancelled();
        verify(projection).getTotalEnrolled();
        verify(projection).getAverageFillRate();
        verifyNoMoreInteractions(trainerRepository, projection);
    }

    @Test
    void returnsEmptyListWhenNoTrainersMatch() {
        when(trainerRepository.findTrainerWorkload(EXPECTED_START, EXPECTED_END)).thenReturn(List.of());

        assertThat(calculator.calculate(FROM, TO)).isEmpty();

        verify(trainerRepository).findTrainerWorkload(EXPECTED_START, EXPECTED_END);
        verifyNoInteractions(projection);
        verifyNoMoreInteractions(trainerRepository);
    }
}
