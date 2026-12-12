package com.example.fitnessclub.web.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = RequestDtoValidationTest.TestConfiguration.class)
class RequestDtoValidationTest {

    private static final Instant NOW = Instant.now();
    private static final UUID ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final String VALID_EMAIL = "member@example.com";
    private static final Instant FUTURE = NOW.plusSeconds(60);

    @Autowired
    private Validator validator;

    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration(ValidationAutoConfiguration.class)
    static class TestConfiguration {
    }

    @Test
    void acceptsValidTrainerMemberEnrollmentAndReportRequests() {
        // Given
        // When
        // Then
        assertThat(validator.validate(new TrainerRequestDto("Trainer", VALID_EMAIL, "Strength"))).isEmpty();
        assertThat(validator.validate(new MemberRequestDto("Member", VALID_EMAIL, "555-0100"))).isEmpty();
        assertThat(validator.validate(new EnrollmentRequestDto(ID))).isEmpty();
        assertThat(validator.validate(new TrainerWorkloadRequestDto(
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 2)
        ))).isEmpty();
    }

    @Test
    void rejectsBlankNamesMalformedEmailsAndNullEnrollmentMember() {
        // Given
        // When
        // Then
        assertThat(paths(new TrainerRequestDto(" ", "invalid-email", null)))
                .contains("fullName", "email");
        assertThat(paths(new MemberRequestDto("", "invalid-email", null)))
                .contains("fullName", "email");
        assertThat(paths(new EnrollmentRequestDto(null))).contains("memberId");
    }

    @Test
    void enforcesTextLengthLimits() {
        // Given
        // When
        // Then
        assertThat(paths(new TrainerRequestDto(
                "T".repeat(ApiLimits.FULL_NAME_MAX_LENGTH + 1),
                VALID_EMAIL,
                null
        ))).contains("fullName");
        assertThat(paths(new TrainerRequestDto(
                "Trainer",
                VALID_EMAIL,
                "S".repeat(ApiLimits.SPECIALIZATION_MAX_LENGTH + 1)
        ))).contains("specialization");
        assertThat(paths(new MemberRequestDto(
                "Member",
                VALID_EMAIL,
                "P".repeat(ApiLimits.PHONE_MAX_LENGTH + 1)
        ))).contains("phone");
    }

    @Test
    void createSessionRequiresFutureStartAndBoundedDurationAndCapacity() {
        // Given
        ClassSessionCreateRequestDto valid = new ClassSessionCreateRequestDto(
                "Training",
                ID,
                FUTURE,
                ApiLimits.MIN_SESSION_DURATION_MINUTES,
                ApiLimits.MIN_SESSION_CAPACITY
        );
        // When
        // Then
        assertThat(validator.validate(valid)).isEmpty();

        assertThat(paths(new ClassSessionCreateRequestDto(
                "Training",
                ID,
                NOW,
                ApiLimits.MIN_SESSION_DURATION_MINUTES - 1,
                0
        ))).contains("startTime", "durationMinutes", "capacity");

        assertThat(paths(new ClassSessionCreateRequestDto(
                "Training",
                ID,
                FUTURE,
                ApiLimits.MAX_SESSION_DURATION_MINUTES + 1,
                ApiLimits.MIN_SESSION_CAPACITY
        ))).contains("durationMinutes");
    }

    @Test
    void updateSessionDoesNotRequireFutureStartButEnforcesDurationAndCapacity() {
        // Given
        ClassSessionUpdateRequestDto valid = new ClassSessionUpdateRequestDto(
                "Training",
                ID,
                NOW,
                ApiLimits.MAX_SESSION_DURATION_MINUTES,
                ApiLimits.MIN_SESSION_CAPACITY
        );
        // When
        // Then
        assertThat(validator.validate(valid)).isEmpty();

        assertThat(paths(new ClassSessionUpdateRequestDto(
                "Training",
                ID,
                NOW,
                ApiLimits.MIN_SESSION_DURATION_MINUTES - 1,
                ApiLimits.MIN_SESSION_CAPACITY
        ))).contains("durationMinutes");
    }

    @Test
    void reportRequestRequiresBothDates() {
        // Given
        // When
        // Then
        assertThat(paths(new TrainerWorkloadRequestDto(null, null))).contains("from", "to");
    }

    private Set<String> paths(Object dto) {
        return validator.validate(dto).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }
}