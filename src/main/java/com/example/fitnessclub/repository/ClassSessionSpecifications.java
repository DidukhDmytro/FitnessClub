package com.example.fitnessclub.repository;

import java.time.Instant;
import java.util.UUID;

import com.example.fitnessclub.domain.ClassSession;
import com.example.fitnessclub.domain.enumerate.SessionStatus;
import lombok.experimental.UtilityClass;
import org.springframework.data.jpa.domain.Specification;

@UtilityClass
public class ClassSessionSpecifications {

    private static final String TRAINER_FIELD = "trainer";
    private static final String ID_FIELD = "id";
    private static final String STATUS_FIELD = "status";
    private static final String START_TIME_FIELD = "startTime";

    public Specification<ClassSession> hasTrainer(UUID trainerId) {
        return (root, query, builder) ->
                builder.equal(root.get(TRAINER_FIELD).get(ID_FIELD), trainerId);
    }

    public Specification<ClassSession> hasStatus(SessionStatus status) {
        return (root, query, builder) ->
                builder.equal(root.get(STATUS_FIELD), status);
    }

    public Specification<ClassSession> startsBetween(Instant startOfDate, Instant startOfNextDate) {
        return (root, query, builder) -> builder.and(
                builder.greaterThanOrEqualTo(root.get(START_TIME_FIELD), startOfDate),
                builder.lessThan(root.get(START_TIME_FIELD), startOfNextDate)
        );
    }
}
