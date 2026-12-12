package com.example.fitnessclub.e2e;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.example.fitnessclub.domain.enumerate.ReportStatus;
import com.example.fitnessclub.exception.ApiMessages;
import com.example.fitnessclub.exception.ServiceMessages;
import com.example.fitnessclub.integration.PostgreSqlTestContainerConfiguration;
import com.example.fitnessclub.support.WorkloadTestSupport;
import com.example.fitnessclub.web.dto.ClassSessionCreateRequestDto;
import com.example.fitnessclub.web.dto.ClassSessionResponseDto;
import com.example.fitnessclub.web.dto.EnrollmentRequestDto;
import com.example.fitnessclub.web.dto.EnrollmentResponseDto;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(PostgreSqlTestContainerConfiguration.class)
class ReportWorkflowE2EIT {

    private static final String TEST_TRAINER_NAME = "Report Trainer";
    private static final String TEST_MEMBER_NAME = "Report Member";
    private static final String TEST_SESSION_NAME = "Report Session";
    private static final Instant SESSION_START = Instant.parse("2027-01-02T10:00:00Z");
    private static final int SESSION_DURATION_MINUTES = 45;
    private static final int SESSION_CAPACITY = 2;

    @Autowired
    private RestTestClient restTestClient;

    @Test
    void acceptedReportCompletesAsynchronouslyWithTypedResult() {
        // Given
        // When
        ReportTaskAcceptedResponseDto accepted = restTestClient.post()
                .uri("/api/reports/trainer-workload")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {
                          "from": "2026-01-01",
                          "to": "2026-01-01"
                        }
                        """)
                .exchange()
                // Then
                .expectStatus().isAccepted()
                .expectHeader().exists("Location")
                .expectBody(ReportTaskAcceptedResponseDto.class)
                .returnResult()
                .getResponseBody();

        assertThat(accepted).isNotNull();
        assertThat(accepted.status()).isEqualTo(ReportStatus.PENDING);

        Awaitility.await()
                .atMost(Duration.ofSeconds(10))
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
        assertThat(completed.result()).allSatisfy(row -> assertThat(row.sessionsTotal()).isZero());
        assertThat(completed.startedAt()).isNotNull();
        assertThat(completed.finishedAt()).isNotNull();
    }

    @Test
    void invalidReportPeriodReturnsBadRequest() {
        // Given
        // When
        restTestClient.post()
                .uri("/api/reports/trainer-workload")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {
                          "from": "2026-01-02",
                          "to": "2026-01-01"
                        }
                        """)
                .exchange()
                // Then
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.title").isEqualTo(ApiMessages.INVALID_ARGUMENT_TITLE)
                .jsonPath("$.detail").isEqualTo(ServiceMessages.REPORT_PERIOD_INVALID);
    }

    @Test
    void reportIncludesWorkloadAggregation() {
        // Given
        String uniqueSuffix = UUID.randomUUID().toString();
        // When
        TrainerResponseDto trainer = restTestClient.post()
                .uri("/api/trainers")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new TrainerRequestDto(TEST_TRAINER_NAME, "trainer-" + uniqueSuffix + "@example.com", null))
                .exchange()
                // Then
                .expectStatus().isCreated()
                .expectBody(TrainerResponseDto.class)
                .returnResult()
                .getResponseBody();
        assertThat(trainer).isNotNull();

        MemberResponseDto member = restTestClient.post()
                .uri("/api/members")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new MemberRequestDto(TEST_MEMBER_NAME, "member-" + uniqueSuffix + "@example.com", null))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(MemberResponseDto.class)
                .returnResult()
                .getResponseBody();
        assertThat(member).isNotNull();

        ClassSessionResponseDto session = restTestClient.post()
                .uri("/api/sessions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ClassSessionCreateRequestDto(
                        TEST_SESSION_NAME,
                        trainer.id(),
                        SESSION_START,
                        SESSION_DURATION_MINUTES,
                        SESSION_CAPACITY
                ))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(ClassSessionResponseDto.class)
                .returnResult()
                .getResponseBody();
        assertThat(session).isNotNull();

        EnrollmentResponseDto enrollment = restTestClient.post()
                .uri("/api/sessions/{id}/enrollments", session.id())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new EnrollmentRequestDto(member.id()))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(EnrollmentResponseDto.class)
                .returnResult()
                .getResponseBody();
        assertThat(enrollment).isNotNull();

        ReportTaskAcceptedResponseDto accepted = restTestClient.post()
                .uri("/api/reports/trainer-workload")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new TrainerWorkloadRequestDto(
                        LocalDate.parse("2027-01-02"),
                        LocalDate.parse("2027-01-02")
                ))
                .exchange()
                .expectStatus().isAccepted()
                .expectBody(ReportTaskAcceptedResponseDto.class)
                .returnResult()
                .getResponseBody();
        assertThat(accepted).isNotNull();

        Awaitility.await()
                .atMost(Duration.ofSeconds(10))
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
        assertThat(completed.result()).anySatisfy(
                row -> WorkloadTestSupport.assertWorkloadRow(row, trainer.id(), 1, 1, 1, "0.50")
        );
    }
}