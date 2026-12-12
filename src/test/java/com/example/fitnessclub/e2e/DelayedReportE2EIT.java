package com.example.fitnessclub.e2e;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.UUID;

import com.example.fitnessclub.domain.enumerate.ReportStatus;
import com.example.fitnessclub.exception.ApiMessages;
import com.example.fitnessclub.integration.PostgreSqlTestContainerConfiguration;
import com.example.fitnessclub.web.dto.ClassSessionCreateRequestDto;
import com.example.fitnessclub.web.dto.ClassSessionResponseDto;
import com.example.fitnessclub.web.dto.EnrollmentRequestDto;
import com.example.fitnessclub.web.dto.MemberRequestDto;
import com.example.fitnessclub.web.dto.MemberResponseDto;
import com.example.fitnessclub.web.dto.ReportTaskAcceptedResponseDto;
import com.example.fitnessclub.web.dto.ReportTaskResponseDto;
import com.example.fitnessclub.web.dto.TrainerRequestDto;
import com.example.fitnessclub.web.dto.TrainerResponseDto;
import com.example.fitnessclub.web.dto.TrainerWorkloadRequestDto;
import org.awaitility.Awaitility;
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

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.report.simulated-delay=PT1S"
)
@AutoConfigureRestTestClient
@Import(PostgreSqlTestContainerConfiguration.class)
class DelayedReportE2EIT {

    private static final Duration SIMULATED_DELAY = Duration.ofSeconds(1);
    private static final Duration POLL_INTERVAL = Duration.ofMillis(50);
    private static final Duration REPORT_TIMEOUT = Duration.ofSeconds(10);
    private static final int SESSION_DURATION_MINUTES = 60;

    @Autowired
    private RestTestClient restTestClient;

    @Test
    void acceptsReportBeforeCalculationAndReturnsPersistedTypedResult() {
        String identity = UUID.randomUUID().toString();
        TrainerResponseDto trainer = createTrainer(identity);
        MemberResponseDto member = createMember(identity);
        LocalDate reportDate = LocalDate.now(ZoneOffset.UTC).plusDays(7);
        Instant sessionStart = reportDate.atTime(LocalTime.of(10, 0)).toInstant(ZoneOffset.UTC);

        ClassSessionResponseDto session = restTestClient.post()
                .uri("/api/sessions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ClassSessionCreateRequestDto(
                        "Report session " + identity,
                        trainer.id(),
                        sessionStart,
                        SESSION_DURATION_MINUTES,
                        2
                ))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(ClassSessionResponseDto.class)
                .returnResult()
                .getResponseBody();
        assertThat(session).isNotNull();

        restTestClient.post()
                .uri("/api/sessions/{id}/enrollments", session.id())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new EnrollmentRequestDto(member.id()))
                .exchange()
                .expectStatus().isCreated();

        long requestStartedAt = System.nanoTime();
        var acceptedResult = restTestClient.post()
                .uri("/api/reports/trainer-workload")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new TrainerWorkloadRequestDto(reportDate, reportDate))
                .exchange()
                .expectStatus().isAccepted()
                .expectHeader().exists("Location")
                .expectBody(ReportTaskAcceptedResponseDto.class)
                .returnResult();
        ReportTaskAcceptedResponseDto accepted = acceptedResult.getResponseBody();
        Duration requestDuration = Duration.ofNanos(System.nanoTime() - requestStartedAt);

        assertThat(accepted).isNotNull();
        assertThat(acceptedResult.getResponseHeaders().getLocation().getPath())
                .isEqualTo("/api/reports/" + accepted.id());
        assertThat(requestDuration).isLessThan(SIMULATED_DELAY);
        assertThat(accepted.status()).isEqualTo(ReportStatus.PENDING);

        var immediate = restTestClient.get()
                .uri("/api/reports/{id}", accepted.id())
                .exchange()
                .expectStatus().isOk()
                .expectBody(ReportTaskResponseDto.class)
                .returnResult()
                .getResponseBody();
        assertThat(immediate).isNotNull();
        assertThat(immediate.status()).isIn(ReportStatus.PENDING, ReportStatus.RUNNING);

        Awaitility.await()
                .pollInterval(POLL_INTERVAL)
                .atMost(REPORT_TIMEOUT)
                .untilAsserted(() -> restTestClient.get()
                        .uri("/api/reports/{id}", accepted.id())
                        .exchange()
                        .expectStatus().isOk()
                        .expectBody()
                        .jsonPath("$.status").isEqualTo(ReportStatus.DONE.name()));

        ReportTaskResponseDto completed = restTestClient.get()
                .uri("/api/reports/{id}", accepted.id())
                .exchange()
                .expectStatus().isOk()
                .expectBody(ReportTaskResponseDto.class)
                .returnResult()
                .getResponseBody();
        assertThat(completed).isNotNull();
        assertThat(completed.result()).anySatisfy(row -> {
            assertThat(row.trainerId()).isEqualTo(trainer.id());
            assertThat(row.sessionsTotal()).isEqualTo(1);
            assertThat(row.scheduled()).isEqualTo(1);
            assertThat(row.completed()).isZero();
            assertThat(row.cancelled()).isZero();
            assertThat(row.totalEnrolled()).isEqualTo(1);
            assertThat(row.averageFillRate()).isEqualByComparingTo("0.50");
        });
        assertThat(completed.startedAt()).isNotNull();
        assertThat(completed.finishedAt()).isNotNull();
    }

    @Test
    void unknownReportReturns404AndInvalidPeriodReturns400ProblemDetail() {
        ProblemDetail unknown = restTestClient.get()
                .uri("/api/reports/{id}", UUID.randomUUID())
                .exchange()
                .expectStatus().isNotFound()
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();
        assertThat(unknown).isNotNull();
        assertThat(unknown.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
        assertThat(unknown.getTitle()).isEqualTo(ApiMessages.NOT_FOUND_TITLE);

        LocalDate from = LocalDate.now(ZoneOffset.UTC).plusDays(1);
        ProblemDetail invalidPeriod = restTestClient.post()
                .uri("/api/reports/trainer-workload")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new TrainerWorkloadRequestDto(from.plusDays(1), from))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();
        assertThat(invalidPeriod).isNotNull();
        assertThat(invalidPeriod.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(invalidPeriod.getTitle()).isEqualTo(ApiMessages.INVALID_ARGUMENT_TITLE);
        assertThat(invalidPeriod.getDetail()).doesNotContain("SQL", "stack trace", "com.example");
    }

    private TrainerResponseDto createTrainer(String suffix) {
        var result = restTestClient.post()
                .uri("/api/trainers")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new TrainerRequestDto(
                        "Report trainer " + suffix,
                        "report-trainer-" + suffix + "@example.com",
                        null
                ))
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().exists("Location")
                .expectBody(TrainerResponseDto.class)
                .returnResult();
        return result.getResponseBody();
    }

    private MemberResponseDto createMember(String suffix) {
        var result = restTestClient.post()
                .uri("/api/members")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new MemberRequestDto(
                        "Report member " + suffix,
                        "report-member-" + suffix + "@example.com",
                        null
                ))
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().exists("Location")
                .expectBody(MemberResponseDto.class)
                .returnResult();
        return result.getResponseBody();
    }
}
