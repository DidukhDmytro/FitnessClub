package com.example.fitnessclub.support;

import java.util.UUID;

import com.example.fitnessclub.web.dto.TrainerWorkloadRowDto;
import lombok.experimental.UtilityClass;

import static org.assertj.core.api.Assertions.assertThat;

@UtilityClass
public class WorkloadTestSupport {

    public static void assertWorkloadRow(
            TrainerWorkloadRowDto row,
            UUID trainerId,
            long sessionsTotal,
            long scheduled,
            long completed,
            long cancelled,
            long totalEnrolled,
            String averageFillRate
    ) {
        assertThat(row.trainerId()).isEqualTo(trainerId);
        assertThat(row.sessionsTotal()).isEqualTo(sessionsTotal);
        assertThat(row.scheduled()).isEqualTo(scheduled);
        assertThat(row.completed()).isEqualTo(completed);
        assertThat(row.cancelled()).isEqualTo(cancelled);
        assertThat(row.totalEnrolled()).isEqualTo(totalEnrolled);
        assertThat(row.averageFillRate()).isEqualByComparingTo(averageFillRate);
    }

    public static void assertWorkloadRow(
            TrainerWorkloadRowDto row,
            UUID trainerId,
            long sessionsTotal,
            long scheduled,
            long totalEnrolled,
            String averageFillRate
    ) {
        assertThat(row.trainerId()).isEqualTo(trainerId);
        assertThat(row.sessionsTotal()).isEqualTo(sessionsTotal);
        assertThat(row.scheduled()).isEqualTo(scheduled);
        assertThat(row.totalEnrolled()).isEqualTo(totalEnrolled);
        assertThat(row.averageFillRate()).isEqualByComparingTo(averageFillRate);
    }
}
