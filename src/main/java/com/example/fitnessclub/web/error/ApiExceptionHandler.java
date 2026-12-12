package com.example.fitnessclub.web.error;

import java.util.List;

import com.example.fitnessclub.exception.ApiMessages;
import com.example.fitnessclub.exception.BusinessRuleViolationException;
import com.example.fitnessclub.exception.EntityAlreadyExistsException;
import com.example.fitnessclub.exception.EntityNotFoundException;
import com.example.fitnessclub.exception.InvalidArgumentException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.persistence.OptimisticLockException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.converter.HttpMessageNotReadableException;

@RestControllerAdvice
@Slf4j
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String ERRORS_PROPERTY = "errors";

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<Object> handleEntityNotFound(EntityNotFoundException exception) {
        return problem(
                HttpStatus.NOT_FOUND,
                ApiMessages.NOT_FOUND_TITLE,
                exception.getMessage()
        );
    }

    @ExceptionHandler({
            EntityAlreadyExistsException.class,
            BusinessRuleViolationException.class,
            DataIntegrityViolationException.class,
            OptimisticLockingFailureException.class,
            OptimisticLockException.class
    })
    public ResponseEntity<Object> handleConflict(Exception exception) {
        String detail = exception instanceof EntityAlreadyExistsException
                || exception instanceof BusinessRuleViolationException
                ? exception.getMessage()
                : ApiMessages.DATA_CONFLICT_DETAIL;
        return problem(HttpStatus.CONFLICT, ApiMessages.CONFLICT_TITLE, detail);
    }

    @ExceptionHandler(InvalidPaginationException.class)
    public ResponseEntity<Object> handleInvalidPagination(InvalidPaginationException exception) {
        return problem(
                HttpStatus.BAD_REQUEST,
                ApiMessages.BAD_REQUEST_TITLE,
                ApiMessages.INVALID_PAGINATION
        );
    }

    @ExceptionHandler(InvalidArgumentException.class)
    public ResponseEntity<Object> handleInvalidArgument(InvalidArgumentException exception) {
        return problem(
                HttpStatus.BAD_REQUEST,
                ApiMessages.INVALID_ARGUMENT_TITLE,
                exception.getMessage()
        );
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Object> handleConstraintViolation(ConstraintViolationException exception) {
        List<String> errors = exception.getConstraintViolations().stream()
                .map(this::formatConstraintViolation)
                .toList();
        return validationProblem(errors);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception exception) {
        log.error(ApiMessages.UNEXPECTED_ERROR, exception);
        return problem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                ApiMessages.INTERNAL_SERVER_ERROR_TITLE,
                ApiMessages.INVALID_SERVER_ERROR_DETAIL
        );
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        List<String> errors = exception.getBindingResult().getFieldErrors().stream()
                .map(this::formatFieldError)
                .toList();
        return validationProblem(headers, status, errors);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        return problem(headers, status, ApiMessages.BAD_REQUEST_TITLE, ApiMessages.BAD_REQUEST_DETAIL);
    }

    @Override
    protected ResponseEntity<Object> handleNoHandlerFoundException(
            NoHandlerFoundException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        return problem(headers, HttpStatus.NOT_FOUND, ApiMessages.NOT_FOUND_TITLE, ApiMessages.NOT_FOUND_DETAIL);
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        return problem(headers, HttpStatus.NOT_FOUND, ApiMessages.NOT_FOUND_TITLE, ApiMessages.NOT_FOUND_DETAIL);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        return problem(headers, HttpStatus.BAD_REQUEST, ApiMessages.BAD_REQUEST_TITLE, ApiMessages.BAD_REQUEST_DETAIL);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        return problem(headers, HttpStatus.BAD_REQUEST, ApiMessages.BAD_REQUEST_TITLE, ApiMessages.BAD_REQUEST_DETAIL);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception,
            Object body,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        if (status.value() == HttpStatus.NOT_FOUND.value()) {
            return problem(headers, status, ApiMessages.NOT_FOUND_TITLE, ApiMessages.NOT_FOUND_DETAIL);
        }
        if (status.is4xxClientError()) {
            return problem(headers, status, ApiMessages.BAD_REQUEST_TITLE, ApiMessages.BAD_REQUEST_DETAIL);
        }
        if (status.is5xxServerError()) {
            return problem(
                    headers,
                    status,
                    ApiMessages.INTERNAL_SERVER_ERROR_TITLE,
                    ApiMessages.INVALID_SERVER_ERROR_DETAIL
            );
        }
        return super.handleExceptionInternal(exception, body, headers, status, request);
    }

    private ResponseEntity<Object> validationProblem(List<String> errors) {
        return validationProblem(new HttpHeaders(), HttpStatus.BAD_REQUEST, errors);
    }

    private ResponseEntity<Object> validationProblem(HttpHeaders headers, HttpStatusCode status, List<String> errors) {
        ProblemDetail detail = createProblem(
                status,
                ApiMessages.VALIDATION_TITLE,
                ApiMessages.VALIDATION_FAILED
        );
        detail.setProperty(ERRORS_PROPERTY, errors);
        return ResponseEntity.status(status).headers(headers).body(detail);
    }

    private ResponseEntity<Object> problem(HttpStatus status, String title, String detail) {
        return problem(new HttpHeaders(), status, title, detail);
    }

    private ResponseEntity<Object> problem(HttpHeaders headers, HttpStatusCode status, String title, String detail) {
        return ResponseEntity.status(status)
                .headers(headers)
                .body(createProblem(status, title, detail));
    }

    private ProblemDetail createProblem(HttpStatusCode status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }

    private String formatFieldError(FieldError error) {
        return ApiMessages.FIELD_ERROR_FORMAT.formatted(error.getField(), error.getDefaultMessage());
    }

    private String formatConstraintViolation(ConstraintViolation<?> violation) {
        return ApiMessages.FIELD_ERROR_FORMAT.formatted(violation.getPropertyPath(), violation.getMessage());
    }
}
