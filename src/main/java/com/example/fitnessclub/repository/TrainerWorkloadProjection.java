package com.example.fitnessclub.repository;

import java.math.BigDecimal;
import java.util.UUID;

public interface TrainerWorkloadProjection {

    UUID getTrainerId();

    String getTrainerName();

    Long getSessionsTotal();

    Long getScheduled();

    Long getCompleted();

    Long getCancelled();

    Long getTotalEnrolled();

    BigDecimal getAverageFillRate();
}
