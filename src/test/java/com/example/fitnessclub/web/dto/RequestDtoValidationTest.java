package com.example.fitnessclub.web.dto;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RequestDtoValidationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final UUID ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final String VALID_EMAIL = "member@example.com";
    private static final Instant FUTURE = NOW.plusSeconds(60);

    private ValidatorFactory validatorFactory;
    private Validator validator;

    @BeforeEach
    void setUp() {
        validatorFactory = Validation.byDefaultProvider()
                .configure()
                .clockProvider(() -> FIXED_CLOCK)
                .buildValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterEach
    void tearDown() {
        validatorFactory.close();
    }

    @Test
    void acceptsValidTrainerMemberEnrollmentAndReportRequests() {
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
        assertThat(paths(new TrainerRequestDto(" ", "invalid-email", null)))
                .contains("fullName", "email");
        assertThat(paths(new MemberRequestDto("", "invalid-email", null)))
                .contains("fullName", "email");
        assertThat(paths(new EnrollmentRequestDto(null))).contains("memberId");
    }

    @Test
    void enforcesTextLengthLimits() {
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
        ClassSessionCreateRequestDto valid = new ClassSessionCreateRequestDto(
                "Training",
                ID,
                FUTURE,
                ApiLimits.MIN_SESSION_DURATION_MINUTES,
                ApiLimits.MIN_SESSION_CAPACITY
        );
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
        ClassSessionUpdateRequestDto valid = new ClassSessionUpdateRequestDto(
                "Training",
                ID,
                NOW,
                ApiLimits.MAX_SESSION_DURATION_MINUTES,
                ApiLimits.MIN_SESSION_CAPACITY
        );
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
        assertThat(paths(new TrainerWorkloadRequestDto(null, null))).contains("from", "to");
    }

    private Set<String> paths(Object dto) {
        return validator.validate(dto).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }
}
