package com.example.fitnessclub.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.fitnessclub.domain.ClassSession;
import com.example.fitnessclub.domain.Enrollment;
import com.example.fitnessclub.domain.Member;
import com.example.fitnessclub.domain.enumerate.EnrollmentStatus;
import com.example.fitnessclub.exception.BusinessRuleViolationException;
import com.example.fitnessclub.exception.EntityNotFoundException;
import com.example.fitnessclub.exception.ServiceMessages;
import com.example.fitnessclub.repository.ClassSessionRepository;
import com.example.fitnessclub.repository.EnrollmentRepository;
import com.example.fitnessclub.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class EnrollmentService {

    private static final Duration ENROLLMENT_CUTOFF = Duration.ofHours(2);

    private final ClassSessionRepository classSessionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final MemberRepository memberRepository;
    private final Clock clock;

    public Enrollment enroll(UUID sessionId, UUID memberId) {
        ClassSession session = classSessionRepository.findByIdForEnroll(sessionId);
        if (session == null) {
            throw new EntityNotFoundException(ClassSession.class, sessionId);
        }
        SessionServiceRules.requireScheduled(session);
        requireEnrollmentWindowOpen(session);

        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new EntityNotFoundException(Member.class, memberId));

        if (enrollmentRepository.existsBySessionIdAndMemberId(sessionId, memberId)) {
            throw new BusinessRuleViolationException(ServiceMessages.ALREADY_ENROLLED);
        }
        long activeEnrollments = enrollmentRepository.countBySessionIdAndStatus(sessionId, EnrollmentStatus.ACTIVE);
        if (activeEnrollments >= session.getCapacity()) {
            throw new BusinessRuleViolationException(ServiceMessages.SESSION_FULL);
        }

        Enrollment enrollment = new Enrollment();
        enrollment.setSession(session);
        enrollment.setMember(member);
        enrollment.setStatus(EnrollmentStatus.ACTIVE);
        enrollment.setEnrolledAt(clock.instant());
        return enrollmentRepository.save(enrollment);
    }

    public void unenroll(UUID sessionId, UUID memberId) {
        ClassSession session = requireSession(sessionId);
        SessionServiceRules.requireScheduled(session);
        requireEnrollmentWindowOpen(session);

        Enrollment enrollment = enrollmentRepository.findBySessionIdAndMemberId(sessionId, memberId)
                .orElseThrow(() -> new EntityNotFoundException(
                        Enrollment.class,
                        sessionId + "/" + memberId
                ));
        enrollmentRepository.delete(enrollment);
    }

    @Transactional(readOnly = true)
    public List<Enrollment> list(UUID sessionId) {
        requireSession(sessionId);
        return enrollmentRepository.findAllBySessionId(sessionId);
    }

    private void requireEnrollmentWindowOpen(ClassSession session) {
        Instant latestAllowedTime = session.getStartTime().minus(ENROLLMENT_CUTOFF);
        if (clock.instant().isAfter(latestAllowedTime)) {
            throw new BusinessRuleViolationException(ServiceMessages.ENROLLMENT_WINDOW_CLOSED);
        }
    }

    private ClassSession requireSession(UUID id) {
        return classSessionRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(ClassSession.class, id));
    }
}
