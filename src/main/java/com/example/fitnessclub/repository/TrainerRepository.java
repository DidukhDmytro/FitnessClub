package com.example.fitnessclub.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.fitnessclub.domain.Trainer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TrainerRepository extends JpaRepository<Trainer, UUID> {

    boolean existsByEmail(String email);

    @Query(value = """
            SELECT t.id AS "trainerId",
                   t.full_name AS "trainerName",
                   COUNT(sm.session_id) AS "sessionsTotal",
                   COUNT(sm.session_id) FILTER (WHERE sm.status = 'SCHEDULED') AS "scheduled",
                   COUNT(sm.session_id) FILTER (WHERE sm.status = 'COMPLETED') AS "completed",
                   COUNT(sm.session_id) FILTER (WHERE sm.status = 'CANCELLED') AS "cancelled",
                   COALESCE(SUM(sm.active_enrollments), 0) AS "totalEnrolled",
                   COALESCE(ROUND(AVG(sm.active_enrollments::numeric / NULLIF(sm.capacity, 0)), 2), 0) AS "averageFillRate"
            FROM trainers t
            LEFT JOIN (
                SELECT cs.id AS session_id,
                       cs.trainer_id,
                       cs.status,
                       cs.capacity,
                       COUNT(e.id) FILTER (WHERE e.status = 'ACTIVE') AS active_enrollments
                FROM class_sessions cs
                LEFT JOIN enrollments e ON e.session_id = cs.id
                WHERE cs.start_time >= :periodStart AND cs.start_time < :periodEnd
                GROUP BY cs.id, cs.trainer_id, cs.status, cs.capacity
            ) sm ON sm.trainer_id = t.id
            GROUP BY t.id, t.full_name
            """, nativeQuery = true)
    List<TrainerWorkloadProjection> findTrainerWorkload(
            @Param("periodStart") Instant periodStart,
            @Param("periodEnd") Instant periodEnd
    );
}
