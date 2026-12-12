package com.example.fitnessclub.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.example.fitnessclub.domain.ClassSession;
import com.example.fitnessclub.domain.enumerate.SessionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClassSessionRepository extends JpaRepository<ClassSession, UUID>, JpaSpecificationExecutor<ClassSession> {

    boolean existsByTrainerId(UUID trainerId);

    boolean existsByTrainerIdAndStatusNotAndStartTimeLessThanAndEndTimeGreaterThan(
            UUID trainerId,
            SessionStatus excludedStatus,
            Instant proposedEndTime,
            Instant proposedStartTime
    );

    boolean existsByTrainerIdAndStatusNotAndIdNotAndStartTimeLessThanAndEndTimeGreaterThan(
            UUID trainerId,
            SessionStatus excludedStatus,
            UUID excludedSessionId,
            Instant proposedEndTime,
            Instant proposedStartTime
    );

    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("""
        SELECT session
        FROM ClassSession session
        WHERE session.id = :id
        """)
    Optional<ClassSession> findByIdForEnroll(@Param("id") UUID id);
}
