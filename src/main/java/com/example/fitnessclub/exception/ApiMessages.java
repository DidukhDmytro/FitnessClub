package com.example.fitnessclub.exception;

import lombok.experimental.UtilityClass;

@UtilityClass
public class ApiMessages {

    public static final String FULL_NAME_REQUIRED = "Full name is required";
    public static final String FULL_NAME_TOO_LONG = "Full name must be at most 255 characters";
    public static final String EMAIL_REQUIRED = "Email is required";
    public static final String EMAIL_INVALID = "Email must be valid";
    public static final String EMAIL_TOO_LONG = "Email must be at most 320 characters";
    public static final String SPECIALIZATION_TOO_LONG = "Specialization must be at most 255 characters";
    public static final String PHONE_TOO_LONG = "Phone must be at most 50 characters";
    public static final String SESSION_NAME_REQUIRED = "Session name is required";
    public static final String SESSION_NAME_TOO_LONG = "Session name must be at most 255 characters";
    public static final String SESSION_TRAINER_REQUIRED = "Trainer is required";
    public static final String SESSION_START_REQUIRED = "Session start time is required";
    public static final String SESSION_START_FUTURE = "Session start time must be in the future";
    public static final String SESSION_DURATION_MIN = "Session duration must be at least 15 minutes";
    public static final String SESSION_DURATION_MAX = "Session duration must be at most 480 minutes";
    public static final String SESSION_CAPACITY_MIN = "Session capacity must be at least one";
    public static final String MEMBER_ID_REQUIRED = "Member is required";
    public static final String REPORT_FROM_REQUIRED = "Report start date is required";
    public static final String REPORT_TO_REQUIRED = "Report end date is required";

    public static final String VALIDATION_TITLE = "Validation failed";
    public static final String VALIDATION_FAILED = "Request validation failed";
    public static final String BAD_REQUEST_TITLE = "Bad request";
    public static final String BAD_REQUEST_DETAIL = "The request could not be processed";
    public static final String NOT_FOUND_TITLE = "Not found";
    public static final String NOT_FOUND_DETAIL = "The requested resource was not found";
    public static final String CONFLICT_TITLE = "Conflict";
    public static final String DATA_CONFLICT_DETAIL = "The request conflicts with the current resource state";
    public static final String INVALID_PAGINATION = "Invalid page, size, or sort parameter";
    public static final String INVALID_ARGUMENT_TITLE = "Invalid argument";
    public static final String FIELD_ERROR_FORMAT = "%s: %s";
    public static final String INTERNAL_SERVER_ERROR_TITLE = "Internal server error";
    public static final String INVALID_SERVER_ERROR_DETAIL = "The server could not complete the request";
    public static final String UNEXPECTED_ERROR = "An unexpected error occurred";
}
