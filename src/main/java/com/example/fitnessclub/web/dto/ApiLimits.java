package com.example.fitnessclub.web.dto;

import lombok.experimental.UtilityClass;

@UtilityClass
public class ApiLimits {

    public static final int FULL_NAME_MAX_LENGTH = 255;
    public static final int EMAIL_MAX_LENGTH = 320;
    public static final int SPECIALIZATION_MAX_LENGTH = 255;
    public static final int PHONE_MAX_LENGTH = 50;
    public static final int SESSION_NAME_MAX_LENGTH = 255;
    public static final int MIN_SESSION_DURATION_MINUTES = 15;
    public static final int MAX_SESSION_DURATION_MINUTES = 480;
    public static final int MIN_SESSION_CAPACITY = 1;
}
