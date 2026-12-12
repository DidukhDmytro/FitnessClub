package com.example.fitnessclub.web.mapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.fitnessclub.domain.ClassSession;
import com.example.fitnessclub.domain.Enrollment;
import com.example.fitnessclub.domain.Member;
import com.example.fitnessclub.domain.Trainer;
import com.example.fitnessclub.domain.enumerate.EnrollmentStatus;
import com.example.fitnessclub.domain.enumerate.SessionStatus;
import com.example.fitnessclub.web.dto.ClassSessionResponseDto;
import com.example.fitnessclub.web.dto.EnrollmentResponseDto;
import com.example.fitnessclub.web.dto.MemberResponseDto;
import com.example.fitnessclub.web.dto.PageResponseDto;
import com.example.fitnessclub.web.dto.TrainerResponseDto;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EntityMapperTest {

    private static final UUID TRAINER_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID MEMBER_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID SESSION_ID = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
    private static final UUID ENROLLMENT_ID = UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");
    private static final Instant START = Instant.parse("2026-02-01T10:00:00Z");
    private static final Instant END = Instant.parse("2026-02-01T11:00:00Z");

    @Test
    void mapsTrainerAndPageMetadata() {
        Trainer trainer = new Trainer("Trainer", "trainer@example.com", "Strength");
        ReflectionTestUtils.setField(trainer, "id", TRAINER_ID);
        trainer.setFullName("Trainer");
        trainer.setEmail("trainer@example.com");
        trainer.setSpecialization("Strength");
        ReflectionTestUtils.setField(trainer, "version", 4L);
        TrainerMapper mapper = new TrainerMapper();

        assertThat(mapper.toResponse(trainer)).isEqualTo(
                new TrainerResponseDto(TRAINER_ID, "Trainer", "trainer@example.com", "Strength")
        );

        PageResponseDto<TrainerResponseDto> page = mapper.toPageResponse(
                new PageImpl<>(List.of(trainer), PageRequest.of(1, 2), 5)
        );
        assertThat(page.content()).containsExactly(mapper.toResponse(trainer));
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.totalElements()).isEqualTo(5);
        assertThat(page.totalPages()).isEqualTo(3);
    }

    @Test
    void mapsMemberAndPageResponse() {
        Member member = new Member("Member", "member@example.com", "555-0100");
        ReflectionTestUtils.setField(member, "id", MEMBER_ID);
        member.setFullName("Member");
        member.setEmail("member@example.com");
        member.setPhone("555-0100");
        ReflectionTestUtils.setField(member, "version", 2L);
        MemberMapper mapper = new MemberMapper();

        assertThat(mapper.toResponse(member)).isEqualTo(
                new MemberResponseDto(MEMBER_ID, "Member", "member@example.com", "555-0100")
        );
        assertThat(mapper.toPageResponse(new PageImpl<>(List.of(member)))
                .content()).containsExactly(mapper.toResponse(member));
    }

    @Test
    void mapsClassSessionAndPageResponse() {
        Trainer trainer = mock(Trainer.class);
        when(trainer.getId()).thenReturn(TRAINER_ID);
        ClassSession session = mock(ClassSession.class);
        when(session.getId()).thenReturn(SESSION_ID);
        when(session.getName()).thenReturn("Class");
        when(session.getTrainer()).thenReturn(trainer);
        when(session.getStartTime()).thenReturn(START);
        when(session.getDurationMinutes()).thenReturn(60);
        when(session.getEndTime()).thenReturn(END);
        when(session.getCapacity()).thenReturn(12);
        when(session.getStatus()).thenReturn(SessionStatus.SCHEDULED);
        when(session.getVersion()).thenReturn(3L);
        ClassSessionMapper mapper = new ClassSessionMapper();

        ClassSessionResponseDto expected = new ClassSessionResponseDto(
                SESSION_ID,
                "Class",
                TRAINER_ID,
                START,
                60,
                END,
                12,
                SessionStatus.SCHEDULED
        );
        assertThat(mapper.toResponse(session)).isEqualTo(expected);
        assertThat(mapper.toPageResponse(new PageImpl<>(List.of(session))).content()).containsExactly(expected);
    }

    @Test
    void mapsEnrollmentAssociationsToIdentifiers() {
        ClassSession session = mock(ClassSession.class);
        when(session.getId()).thenReturn(SESSION_ID);
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(MEMBER_ID);
        Instant enrolledAt = Instant.parse("2026-01-01T08:00:00Z");
        Enrollment enrollment = mock(Enrollment.class);
        when(enrollment.getId()).thenReturn(ENROLLMENT_ID);
        when(enrollment.getSession()).thenReturn(session);
        when(enrollment.getMember()).thenReturn(member);
        when(enrollment.getStatus()).thenReturn(EnrollmentStatus.ACTIVE);
        when(enrollment.getEnrolledAt()).thenReturn(enrolledAt);

        assertThat(new EnrollmentMapper().toResponse(enrollment)).isEqualTo(
                new EnrollmentResponseDto(
                        ENROLLMENT_ID,
                        SESSION_ID,
                        MEMBER_ID,
                        EnrollmentStatus.ACTIVE,
                        enrolledAt
                )
        );
    }
}
