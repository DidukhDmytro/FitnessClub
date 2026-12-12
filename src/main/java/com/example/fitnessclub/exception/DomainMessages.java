package com.example.fitnessclub.exception;

import lombok.experimental.UtilityClass;

@UtilityClass
public class DomainMessages {

    public static final String ENTITY_NOT_FOUND = "%s with id %s was not found";
    public static final String ENTITY_ALREADY_EXISTS = "%s with %s '%s' already exists";
    public static final String EMAIL_PROPERTY = "email";
}
