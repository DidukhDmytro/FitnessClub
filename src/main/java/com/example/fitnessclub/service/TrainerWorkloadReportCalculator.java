package com.example.fitnessclub.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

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

    @Transactional(readOnly = true)
    public List<TrainerWorkloadRow> calculate(LocalDate from, LocalDate to) {
        Instant periodStart = from.atStartOfDay(appZone).toInstant();
        Instant periodEnd = to.plusDays(DAYS_TO_INCLUDE_END_DATE).atStartOfDay(appZone).toInstant();
        return trainerRepository.findTrainerWorkload(periodStart, periodEnd).stream()
                .map(this::toRow)
                .toList();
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
