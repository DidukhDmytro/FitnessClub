package com.example.fitnessclub.web.error;

import java.util.UUID;
import java.util.Set;

import com.example.fitnessclub.exception.ApiMessages;
import com.example.fitnessclub.exception.BusinessRuleViolationException;
import com.example.fitnessclub.exception.EntityAlreadyExistsException;
import com.example.fitnessclub.exception.EntityNotFoundException;
import com.example.fitnessclub.exception.InvalidArgumentException;
import jakarta.persistence.OptimisticLockException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.TypeMismatchException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.converter.HttpMessageNotReadableException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ApiExceptionHandlerTest.TestController.class)
@Import({ApiExceptionHandler.class, ApiExceptionHandlerTest.TestController.class})
class ApiExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void mapsNotFoundTo404ProblemDetail() throws Exception {
        // Given
        // When
        mockMvc.perform(get("/test/not-found"))
                // Then
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value(ApiMessages.NOT_FOUND_TITLE))
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @Test
    void mapsBusinessAndUniquenessExceptionsTo409() throws Exception {
        // Given
        // When
        mockMvc.perform(get("/test/business"))
                // Then
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value(ApiMessages.CONFLICT_TITLE))
                .andExpect(jsonPath("$.detail").value("Rule violation"));

        mockMvc.perform(get("/test/duplicate"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value(ApiMessages.CONFLICT_TITLE));
    }

    @Test
    void mapsDatabaseAndOptimisticLockConflictsWithoutLeakingDetails() throws Exception {
        // Given
        for (String path : new String[]{"integrity", "optimistic", "jpa-optimistic"}) {
            // When
            String response = mockMvc.perform(get("/test/" + path))
                    // Then
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.title").value(ApiMessages.CONFLICT_TITLE))
                    .andExpect(jsonPath("$.detail").value(ApiMessages.DATA_CONFLICT_DETAIL))
                    .andReturn().getResponse().getContentAsString();

            assertNoSensitiveLeak(response);
        }
    }

    @Test
    void mapsInvalidArgumentsAndPaginationTo400() throws Exception {
        // Given
        // When
        mockMvc.perform(get("/test/invalid-argument"))
                // Then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value(ApiMessages.INVALID_ARGUMENT_TITLE))
                .andExpect(jsonPath("$.detail").value("Invalid period"));

        mockMvc.perform(get("/test/pagination"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value(ApiMessages.BAD_REQUEST_TITLE))
                .andExpect(jsonPath("$.detail").value(ApiMessages.INVALID_PAGINATION));
    }

    @Test
    void includesFieldErrorsForBeanValidationFailures() throws Exception {
        // Given
        // When
        mockMvc.perform(post("/test/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                // Then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value(ApiMessages.VALIDATION_TITLE))
                .andExpect(jsonPath("$.detail").value(ApiMessages.VALIDATION_FAILED))
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.errors[0]").value("name: must not be blank"));
    }

    @Test
    void includesConstraintViolationsAsValidationErrors() throws Exception {
        // Given
        // When
        mockMvc.perform(get("/test/constraint-violation"))
                // Then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value(ApiMessages.VALIDATION_TITLE))
                .andExpect(jsonPath("$.detail").value(ApiMessages.VALIDATION_FAILED))
                .andExpect(jsonPath("$.errors").value(org.hamcrest.Matchers.contains("request.name: must not be blank")));
    }

    @Test
    void mapsMalformedJsonAndTypeMismatchToSanitized400() throws Exception {
        // Given
        // When
        mockMvc.perform(get("/test/malformed-json"))
                // Then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value(ApiMessages.BAD_REQUEST_TITLE))
                .andExpect(jsonPath("$.detail").value(ApiMessages.BAD_REQUEST_DETAIL));

        mockMvc.perform(get("/test/type-mismatch"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value(ApiMessages.BAD_REQUEST_TITLE))
                .andExpect(jsonPath("$.detail").value(ApiMessages.BAD_REQUEST_DETAIL));
    }

    @Test
    void mapsUnknownRoutesTo404() throws Exception {
        // Given
        // When
        mockMvc.perform(get("/test/unknown"))
                // Then
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value(ApiMessages.NOT_FOUND_TITLE));
    }

    @Test
    void sanitizesUnexpectedServerErrors() throws Exception {
        // Given
        // When
        String response = mockMvc.perform(get("/test/unexpected"))
                // Then
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.title").value(ApiMessages.INTERNAL_SERVER_ERROR_TITLE))
                .andExpect(jsonPath("$.detail").value(ApiMessages.INVALID_SERVER_ERROR_DETAIL))
                .andReturn().getResponse().getContentAsString();

        assertNoSensitiveLeak(response);
    }

    private void assertNoSensitiveLeak(String response) {
        assertThat(response)
                .doesNotContain("SQL", "select", "secret", "SecretEntity", "IllegalStateException");
        assertThat(response).doesNotContain("com.example");
    }

    record ValidationRequest(@NotBlank(message = "must not be blank") String name) {
    }

    @RestController
    static class TestController {

        @GetMapping("/test/not-found")
        void notFound() {
            throw new EntityNotFoundException(String.class, "id");
        }

        @GetMapping("/test/business")
        void business() {
            throw new BusinessRuleViolationException("Rule violation");
        }

        @GetMapping("/test/duplicate")
        void duplicate() {
            throw new EntityAlreadyExistsException(String.class, "email", "duplicate@example.com");
        }

        @GetMapping("/test/integrity")
        void integrity() {
            throw new DataIntegrityViolationException(
                    "SQL select * from users; com.example.SecretEntity"
            );
        }

        @GetMapping("/test/optimistic")
        void optimistic() {
            throw new OptimisticLockingFailureException(
                    "SQL select * from users; com.example.SecretEntity"
            );
        }

        @GetMapping("/test/jpa-optimistic")
        void jpaOptimistic() {
            throw new OptimisticLockException(
                    "SQL select * from users; com.example.SecretEntity"
            );
        }

        @GetMapping("/test/invalid-argument")
        void invalidArgument() {
            throw new InvalidArgumentException("Invalid period");
        }

        @GetMapping("/test/pagination")
        void pagination() {
            throw new InvalidPaginationException();
        }

        @PostMapping("/test/validation")
        void validation(@Valid @RequestBody ValidationRequest request) {
        }

        @GetMapping("/test/constraint-violation")
        void constraintViolation() {
            ConstraintViolation<?> violation = mock(ConstraintViolation.class);
            Path path = mock(Path.class);
            when(path.toString()).thenReturn("request.name");
            when(violation.getPropertyPath()).thenReturn(path);
            when(violation.getMessage()).thenReturn("must not be blank");
            throw new ConstraintViolationException(Set.of(violation));
        }

        @GetMapping("/test/malformed-json")
        void malformedJson() {
            throw new HttpMessageNotReadableException(
                    "secret parser internals",
                    new MockHttpInputMessage(new byte[0])
            );
        }

        @GetMapping("/test/type-mismatch")
        void typeMismatch() {
            throw new TypeMismatchException("invalid uuid", UUID.class);
        }

        @GetMapping("/test/unexpected")
        void unexpected() {
            throw new IllegalStateException(
                    "SELECT * FROM secret; com.example.SecretEntity"
            );
        }
    }
}