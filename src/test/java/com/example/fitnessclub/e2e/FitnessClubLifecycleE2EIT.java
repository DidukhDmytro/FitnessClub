package com.example.fitnessclub.e2e;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.UUID;

import com.example.fitnessclub.domain.enumerate.EnrollmentStatus;
import com.example.fitnessclub.domain.enumerate.SessionStatus;
import com.example.fitnessclub.exception.ApiMessages;
import com.example.fitnessclub.exception.ServiceMessages;
import com.example.fitnessclub.integration.PostgreSqlTestContainerConfiguration;
import com.example.fitnessclub.web.dto.ClassSessionCreateRequestDto;
import com.example.fitnessclub.web.dto.ClassSessionResponseDto;
import com.example.fitnessclub.web.dto.EnrollmentRequestDto;
import com.example.fitnessclub.web.dto.EnrollmentResponseDto;
import com.example.fitnessclub.web.dto.MemberRequestDto;
import com.example.fitnessclub.web.dto.MemberResponseDto;
import com.example.fitnessclub.web.dto.TrainerRequestDto;
import com.example.fitnessclub.web.dto.TrainerResponseDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.test.web.servlet.client.RestTestClient;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(PostgreSqlTestContainerConfiguration.class)
class FitnessClubLifecycleE2EIT {

    private static final int SESSION_DURATION_MINUTES = 60;
    private static final String VALIDATION_JSON = """
            {
              "fullName": "",
              "email": "invalid-email"
            }
            """;

    @Autowired
    private RestTestClient restTestClient;

    @Test
    void completesFullCreateReadFilterEnrollUnenrollAndCompleteLifecycle() {
        // Given
        String identity = UUID.randomUUID().toString();
        TrainerResponseDto trainer = createTrainer(identity);
        MemberResponseDto firstMember = createMember("first-" + identity);
        MemberResponseDto secondMember = createMember("second-" + identity);
        LocalDate sessionDate = futureDate(7);
        ClassSessionResponseDto session = createSession(
                trainer,
                "Lifecycle " + identity,
                sessionStart(sessionDate, 10),
                2
        );

        // When
        // Then
        assertThat(restTestClient.get()
                .uri("/api/sessions/{id}", session.id())
                .exchange()
                .expectStatus().isOk()
                .expectBody(ClassSessionResponseDto.class)
                .returnResult()
                .getResponseBody())
                .extracting(ClassSessionResponseDto::id)
                .isEqualTo(session.id());

        restTestClient.get()
                .uri("/api/sessions?trainerId={trainerId}&date={date}&status=SCHEDULED",
                        trainer.id(), sessionDate)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content.length()").isEqualTo(1)
                .jsonPath("$.content[0].id").isEqualTo(session.id().toString());

        EnrollmentResponseDto firstEnrollment = createEnrollment(session.id(), firstMember.id());
        EnrollmentResponseDto secondEnrollment = createEnrollment(session.id(), secondMember.id());
        assertThat(firstEnrollment.status()).isEqualTo(EnrollmentStatus.ACTIVE);
        assertThat(secondEnrollment.status()).isEqualTo(EnrollmentStatus.ACTIVE);

        restTestClient.get()
                .uri("/api/sessions/{id}/enrollments", session.id())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[0].status").isEqualTo(EnrollmentStatus.ACTIVE.name())
                .jsonPath("$[1].status").isEqualTo(EnrollmentStatus.ACTIVE.name());

        restTestClient.delete()
                .uri("/api/sessions/{sessionId}/enrollments/{memberId}", session.id(), firstMember.id())
                .exchange()
                .expectStatus().isNoContent();

        restTestClient.get()
                .uri("/api/sessions/{id}/enrollments", session.id())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].memberId").isEqualTo(secondMember.id().toString());

        ClassSessionResponseDto completed = restTestClient.post()
                .uri("/api/sessions/{id}/complete", session.id())
                .exchange()
                .expectStatus().isOk()
                .expectBody(ClassSessionResponseDto.class)
                .returnResult()
                .getResponseBody();
        assertThat(completed).isNotNull();
        assertThat(completed.status()).isEqualTo(SessionStatus.COMPLETED);
    }

    @Test
    void rejectsDuplicateEnrollmentAndCapacityOverflowWithConflictProblems() {
        // Given
        String identity = UUID.randomUUID().toString();
        TrainerResponseDto trainer = createTrainer(identity);
        MemberResponseDto member = createMember(identity);
        MemberResponseDto extraMember = createMember("extra-" + identity);
        ClassSessionResponseDto session = createSession(
                trainer,
                "Capacity " + identity,
                sessionStart(futureDate(8), 10),
                1
        );

        createEnrollment(session.id(), member.id());
        // When
        ProblemDetail duplicate = restTestClient.post()
                .uri("/api/sessions/{id}/enrollments", session.id())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new EnrollmentRequestDto(member.id()))
                .exchange()
                // Then
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();
        assertSafeProblem(duplicate, HttpStatus.CONFLICT);

        ProblemDetail full = restTestClient.post()
                .uri("/api/sessions/{id}/enrollments", session.id())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new EnrollmentRequestDto(extraMember.id()))
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();
        assertSafeProblem(full, HttpStatus.CONFLICT);
    }

    @Test
    void rejectsOverlapsAndCancelledSessionActionsWhilePersistingCancellation() {
        // Given
        String identity = UUID.randomUUID().toString();
        TrainerResponseDto trainer = createTrainer(identity);
        MemberResponseDto enrolledMember = createMember(identity);
        MemberResponseDto newMember = createMember("new-" + identity);
        Instant firstStart = sessionStart(futureDate(9), 10);
        ClassSessionResponseDto existing = createSession(trainer, "Existing " + identity, firstStart, 2);

        // When
        ProblemDetail overlap = restTestClient.post()
                .uri("/api/sessions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ClassSessionCreateRequestDto(
                        "Overlapping " + identity,
                        trainer.id(),
                        firstStart.plus(Duration.ofMinutes(30)),
                        SESSION_DURATION_MINUTES,
                        2
                ))
                .exchange()
                // Then
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();
        assertSafeProblem(overlap, HttpStatus.CONFLICT);

        Instant cancellationStart = sessionStart(futureDate(11), 10);
        ClassSessionResponseDto cancelledSession = createSession(
                trainer,
                "Cancelled " + identity,
                cancellationStart,
                2
        );
        createEnrollment(cancelledSession.id(), enrolledMember.id());

        ClassSessionResponseDto cancelled = restTestClient.post()
                .uri("/api/sessions/{id}/cancel", cancelledSession.id())
                .exchange()
                .expectStatus().isOk()
                .expectBody(ClassSessionResponseDto.class)
                .returnResult()
                .getResponseBody();
        assertThat(cancelled).isNotNull();
        assertThat(cancelled.status()).isEqualTo(SessionStatus.CANCELLED);

        restTestClient.get()
                .uri("/api/sessions/{id}/enrollments", cancelledSession.id())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].status").isEqualTo(EnrollmentStatus.CANCELLED.name());

        ProblemDetail enrollmentAfterCancel = restTestClient.post()
                .uri("/api/sessions/{id}/enrollments", cancelledSession.id())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new EnrollmentRequestDto(newMember.id()))
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();
        assertSafeProblem(enrollmentAfterCancel, HttpStatus.CONFLICT);

        ProblemDetail completionAfterCancel = restTestClient.post()
                .uri("/api/sessions/{id}/complete", cancelledSession.id())
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();
        assertSafeProblem(completionAfterCancel, HttpStatus.CONFLICT);
        assertThat(existing.status()).isEqualTo(SessionStatus.SCHEDULED);
    }

    @Test
    void rejectsEnrollmentLessThanTwoHoursBeforeSession() {
        // Given
        String identity = UUID.randomUUID().toString();
        TrainerResponseDto trainer = createTrainer(identity);
        MemberResponseDto member = createMember(identity);
        ClassSessionResponseDto session = createSession(
                trainer,
                "Near start " + identity,
                Instant.now().plus(Duration.ofMinutes(119)),
                2
        );

        // When
        ProblemDetail problem = restTestClient.post()
                .uri("/api/sessions/{id}/enrollments", session.id())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new EnrollmentRequestDto(member.id()))
                .exchange()
                // Then
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();

        assertSafeProblem(problem, HttpStatus.CONFLICT);
        assertThat(problem.getDetail()).isEqualTo(ServiceMessages.ENROLLMENT_WINDOW_CLOSED);
    }

    @Test
    void mapsValidationUnknownIdentifiersTypeErrorsAndDuplicateEmailToSafeProblems() {
        // Given
        // When
        ProblemDetail validation = restTestClient.post()
                .uri("/api/trainers")
                .contentType(MediaType.APPLICATION_JSON)
                .body(VALIDATION_JSON)
                .exchange()
                // Then
                .expectStatus().isBadRequest()
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();
        assertSafeProblem(validation, HttpStatus.BAD_REQUEST);
        assertThat(validation.getTitle()).isEqualTo(ApiMessages.VALIDATION_TITLE);
        assertThat(validation.getProperties()).containsKey("errors");
        assertThat(validation.getProperties().get("errors").toString())
                .contains("fullName")
                .contains("email");

        restTestClient.get()
                .uri("/api/trainers/{id}", "not-a-uuid")
                .exchange()
                .expectStatus().isBadRequest();
        restTestClient.get()
                .uri("/api/sessions?date=not-a-date")
                .exchange()
                .expectStatus().isBadRequest();

        ProblemDetail notFound = restTestClient.get()
                .uri("/api/trainers/{id}", UUID.randomUUID())
                .exchange()
                .expectStatus().isNotFound()
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();
        assertSafeProblem(notFound, HttpStatus.NOT_FOUND);

        String email = "duplicate-" + UUID.randomUUID() + "@example.com";
        createTrainerWithEmail(email);
        ProblemDetail duplicateEmail = restTestClient.post()
                .uri("/api/trainers")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new TrainerRequestDto("Duplicate", email, null))
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();
        assertSafeProblem(duplicateEmail, HttpStatus.CONFLICT);
    }

    private TrainerResponseDto createTrainer(String suffix) {
        return createTrainerWithEmail("trainer-" + suffix + "@example.com");
    }

    private TrainerResponseDto createTrainerWithEmail(String email) {
        var result = restTestClient.post()
                .uri("/api/trainers")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new TrainerRequestDto("Trainer " + UUID.randomUUID(), email, null))
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().exists("Location")
                .expectBody(TrainerResponseDto.class)
                .returnResult();
        TrainerResponseDto trainer = result.getResponseBody();
        assertThat(trainer).isNotNull();
        assertThat(result.getResponseHeaders().getLocation().getPath())
                .isEqualTo("/api/trainers/" + trainer.id());
        return trainer;
    }

    private MemberResponseDto createMember(String suffix) {
        var result = restTestClient.post()
                .uri("/api/members")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new MemberRequestDto(
                        "Member " + suffix,
                        "member-" + suffix + "@example.com",
                        null
                ))
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().exists("Location")
                .expectBody(MemberResponseDto.class)
                .returnResult();
        MemberResponseDto member = result.getResponseBody();
        assertThat(member).isNotNull();
        assertThat(result.getResponseHeaders().getLocation().getPath())
                .isEqualTo("/api/members/" + member.id());
        return member;
    }

    private ClassSessionResponseDto createSession(
            TrainerResponseDto trainer,
            String name,
            Instant startTime,
            int capacity
    ) {
        var result = restTestClient.post()
                .uri("/api/sessions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ClassSessionCreateRequestDto(
                        name,
                        trainer.id(),
                        startTime,
                        SESSION_DURATION_MINUTES,
                        capacity
                ))
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().exists("Location")
                .expectBody(ClassSessionResponseDto.class)
                .returnResult();
        ClassSessionResponseDto session = result.getResponseBody();
        assertThat(session).isNotNull();
        assertThat(result.getResponseHeaders().getLocation().getPath())
                .isEqualTo("/api/sessions/" + session.id());
        return session;
    }

    private EnrollmentResponseDto createEnrollment(UUID sessionId, UUID memberId) {
        var result = restTestClient.post()
                .uri("/api/sessions/{id}/enrollments", sessionId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new EnrollmentRequestDto(memberId))
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().exists("Location")
                .expectBody(EnrollmentResponseDto.class)
                .returnResult();
        EnrollmentResponseDto enrollment = result.getResponseBody();
        assertThat(enrollment).isNotNull();
        assertThat(result.getResponseHeaders().getLocation().getPath())
                .isEqualTo("/api/sessions/" + sessionId + "/enrollments/" + memberId);
        return enrollment;
    }

    private LocalDate futureDate(int daysAhead) {
        return LocalDate.now(ZoneOffset.UTC).plusDays(daysAhead);
    }

    private Instant sessionStart(LocalDate date, int hour) {
        return date.atTime(LocalTime.of(hour, 0)).toInstant(ZoneOffset.UTC);
    }

    private void assertSafeProblem(ProblemDetail problem, HttpStatus status) {
        assertThat(problem).isNotNull();
        assertThat(problem.getStatus()).isEqualTo(status.value());
        assertThat(problem.getTitle()).isNotBlank();
        assertThat(problem.getDetail()).doesNotContain("SQL", "stack trace", "com.example", "Exception");
        if (problem.getProperties() != null) {
            assertThat(problem.getProperties()).doesNotContainKeys("trace", "stackTrace", "exception");
        }
    }
}