package com.example.fitnessclub.web.error;

import java.util.List;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ApiExceptionHandlerTest {

    private ApiExceptionHandler handler;

    @BeforeEach
    void setUp() {
        handler = new ApiExceptionHandler();
    }

    @Test
    void mapsNotFoundTo404ProblemDetail() {
        ProblemDetail problem = body(handler.handleEntityNotFound(new EntityNotFoundException(String.class, "id")));

        assertProblem(problem, HttpStatus.NOT_FOUND, ApiMessages.NOT_FOUND_TITLE);
    }

    @Test
    void mapsBusinessAndUniquenessExceptionsTo409() {
        ProblemDetail business = body(handler.handleConflict(new BusinessRuleViolationException("Rule violation")));
        ProblemDetail duplicate = body(handler.handleConflict(
                new EntityAlreadyExistsException(String.class, "email", "duplicate@example.com")
        ));

        assertProblem(business, HttpStatus.CONFLICT, ApiMessages.CONFLICT_TITLE);
        assertThat(business.getDetail()).isEqualTo("Rule violation");
        assertProblem(duplicate, HttpStatus.CONFLICT, ApiMessages.CONFLICT_TITLE);
    }

    @Test
    void mapsDatabaseAndOptimisticLockConflictsWithoutLeakingDetails() {
        String sensitiveDetail = "SQL select * from users; com.example.SecretEntity";
        ProblemDetail integrity = body(handler.handleConflict(new DataIntegrityViolationException(sensitiveDetail)));
        ProblemDetail optimistic = body(handler.handleConflict(new OptimisticLockingFailureException(sensitiveDetail)));
        ProblemDetail jpaOptimistic = body(handler.handleConflict(new OptimisticLockException(sensitiveDetail)));

        for (ProblemDetail problem : List.of(integrity, optimistic, jpaOptimistic)) {
            assertProblem(problem, HttpStatus.CONFLICT, ApiMessages.CONFLICT_TITLE);
            assertThat(problem.getDetail()).isEqualTo(ApiMessages.DATA_CONFLICT_DETAIL);
            assertThat(problem.getDetail()).doesNotContain("SQL", "SecretEntity", "select");
        }
    }

    @Test
    void mapsInvalidArgumentsAndPaginationTo400() {
        ProblemDetail invalidArgument = body(handler.handleInvalidArgument(new InvalidArgumentException("Invalid period")));
        ProblemDetail pagination = body(handler.handleInvalidPagination(new InvalidPaginationException()));

        assertProblem(invalidArgument, HttpStatus.BAD_REQUEST, ApiMessages.INVALID_ARGUMENT_TITLE);
        assertThat(invalidArgument.getDetail()).isEqualTo("Invalid period");
        assertProblem(pagination, HttpStatus.BAD_REQUEST, ApiMessages.BAD_REQUEST_TITLE);
        assertThat(pagination.getDetail()).isEqualTo(ApiMessages.INVALID_PAGINATION);
    }

    @Test
    void includesFieldErrorsForBeanValidationFailures() {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        bindingResult.addError(new FieldError("request", "email", "must be valid"));
        org.springframework.web.bind.MethodArgumentNotValidException exception =
                new org.springframework.web.bind.MethodArgumentNotValidException(null, bindingResult);

        ProblemDetail problem = body(handler.handleMethodArgumentNotValid(
                exception,
                new HttpHeaders(),
                HttpStatus.BAD_REQUEST,
                null
        ));

        assertProblem(problem, HttpStatus.BAD_REQUEST, ApiMessages.VALIDATION_TITLE);
        assertThat(problem.getDetail()).isEqualTo(ApiMessages.VALIDATION_FAILED);
        assertThat(problem.getProperties()).containsEntry("errors", List.of("email: must be valid"));
    }

    @Test
    void includesConstraintViolationsAsValidationErrors() {
        ConstraintViolation<?> violation = mock(ConstraintViolation.class);
        Path path = mock(Path.class);
        when(path.toString()).thenReturn("request.name");
        when(violation.getPropertyPath()).thenReturn(path);
        when(violation.getMessage()).thenReturn("must not be blank");
        ConstraintViolationException exception = new ConstraintViolationException(Set.of(violation));

        ProblemDetail problem = body(handler.handleConstraintViolation(exception));

        assertProblem(problem, HttpStatus.BAD_REQUEST, ApiMessages.VALIDATION_TITLE);
        assertThat(problem.getProperties()).containsEntry("errors", List.of("request.name: must not be blank"));
    }

    @Test
    void mapsMalformedJsonAndTypeMismatchToSanitized400() {
        HttpMessageNotReadableException malformedJson = new HttpMessageNotReadableException(
                "secret parser internals",
                new MockHttpInputMessage(new byte[0])
        );
        ProblemDetail malformed = body(handler.handleHttpMessageNotReadable(
                malformedJson,
                new HttpHeaders(),
                HttpStatus.BAD_REQUEST,
                null
        ));
        ProblemDetail mismatch = body(handler.handleTypeMismatch(
                new org.springframework.beans.TypeMismatchException("invalid uuid", java.util.UUID.class),
                new HttpHeaders(),
                HttpStatus.BAD_REQUEST,
                null
        ));

        assertProblem(malformed, HttpStatus.BAD_REQUEST, ApiMessages.BAD_REQUEST_TITLE);
        assertProblem(mismatch, HttpStatus.BAD_REQUEST, ApiMessages.BAD_REQUEST_TITLE);
        assertThat(malformed.getDetail()).isEqualTo(ApiMessages.BAD_REQUEST_DETAIL);
        assertThat(mismatch.getDetail()).isEqualTo(ApiMessages.BAD_REQUEST_DETAIL);
        assertThat(malformed.getDetail()).doesNotContain("parser", "secret");
    }

    @Test
    void mapsUnknownRoutesTo404() throws Exception {
        ProblemDetail noHandler = body(handler.handleNoHandlerFoundException(
                new NoHandlerFoundException("GET", "/unknown", new HttpHeaders()),
                new HttpHeaders(),
                HttpStatus.NOT_FOUND,
                null
        ));
        ProblemDetail noResource = body(handler.handleNoResourceFoundException(
                new NoResourceFoundException(HttpMethod.GET, "/unknown", "/unknown"),
                new HttpHeaders(),
                HttpStatus.NOT_FOUND,
                null
        ));

        assertProblem(noHandler, HttpStatus.NOT_FOUND, ApiMessages.NOT_FOUND_TITLE);
        assertProblem(noResource, HttpStatus.NOT_FOUND, ApiMessages.NOT_FOUND_TITLE);
        assertThat(noHandler.getDetail()).isEqualTo(ApiMessages.NOT_FOUND_DETAIL);
        assertThat(noResource.getDetail()).isEqualTo(ApiMessages.NOT_FOUND_DETAIL);
    }

    @Test
    void sanitizesUnexpectedServerErrors() {
        ProblemDetail problem = body(handler.handleUnexpected(
                new IllegalStateException("SELECT * FROM secret; com.example.SecretEntity")
        ));

        assertProblem(problem, HttpStatus.INTERNAL_SERVER_ERROR, ApiMessages.INTERNAL_SERVER_ERROR_TITLE);
        assertThat(problem.getDetail()).isEqualTo(ApiMessages.INVALID_SERVER_ERROR_DETAIL);
        assertThat(problem.getDetail()).doesNotContain("SELECT", "secret", "SecretEntity", "IllegalStateException");
    }

    private ProblemDetail body(org.springframework.http.ResponseEntity<Object> response) {
        assertThat(response.getBody()).isInstanceOf(ProblemDetail.class);
        return (ProblemDetail) response.getBody();
    }

    private void assertProblem(ProblemDetail problem, HttpStatus status, String title) {
        assertThat(problem.getStatus()).isEqualTo(status.value());
        assertThat(problem.getTitle()).isEqualTo(title);
        assertThat(problem.getDetail()).isNotBlank();
    }
}
