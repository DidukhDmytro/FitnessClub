package com.example.fitnessclub.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import com.example.fitnessclub.config.ReportProperties;
import com.example.fitnessclub.exception.ServiceMessages;
import com.example.fitnessclub.repository.TrainerRepository;
import com.example.fitnessclub.repository.TrainerWorkloadProjection;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class TrainerWorkloadReportCalculator {

    private static final int DAYS_TO_INCLUDE_END_DATE = 1;

    private final TrainerRepository trainerRepository;
    private final ZoneId appZone;
    private final ReportProperties properties;

    @Transactional(readOnly = true)
    public List<TrainerWorkloadRow> calculate(LocalDate from, LocalDate to) {
        applySimulatedDelay();

        Instant periodStart = from.atStartOfDay(appZone).toInstant();
        Instant periodEnd = to.plusDays(DAYS_TO_INCLUDE_END_DATE).atStartOfDay(appZone).toInstant();
        return trainerRepository.findTrainerWorkload(periodStart, periodEnd).stream()
                .map(this::toRow)
                .toList();
    }

    private void applySimulatedDelay() {
        Duration simulatedDelay = properties.simulatedDelay();
        if (simulatedDelay.isZero()) {
            return;
        }

        // The artificial delay occupies only a report worker, never the HTTP request thread.
        try {
            Thread.sleep(simulatedDelay);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ServiceMessages.REPORT_CALCULATION_INTERRUPTED, exception);
        }
    }

    private TrainerWorkloadRow toRow(TrainerWorkloadProjection projection) {
        return new TrainerWorkloadRow(
                projection.getTrainerId(),
                projection.getTrainerName(),
                projection.getSessionsTotal(),
                projection.getScheduled(),
                projection.getCompleted(),
                projection.getCancelled(),
                projection.getTotalEnrolled(),
                projection.getAverageFillRate()
        );
    }
}
