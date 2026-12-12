package com.example.fitnessclub.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.fitnessclub.domain.Enrollment;
import com.example.fitnessclub.domain.enumerate.EnrollmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnrollmentRepository extends JpaRepository<Enrollment, UUID> {

    long countBySessionIdAndStatus(UUID sessionId, EnrollmentStatus status);

    boolean existsBySessionIdAndMemberId(UUID sessionId, UUID memberId);

    boolean existsBySessionId(UUID sessionId);

    boolean existsByMemberId(UUID memberId);

    List<Enrollment> findAllBySessionId(UUID sessionId);

    Optional<Enrollment> findBySessionIdAndMemberId(UUID sessionId, UUID memberId);
}
