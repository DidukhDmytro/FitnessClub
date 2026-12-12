package com.example.fitnessclub.exception;

public class EntityAlreadyExistsException extends DomainException {

    public EntityAlreadyExistsException(Class<?> entityType, String property, Object value) {
        super(DomainMessages.ENTITY_ALREADY_EXISTS.formatted(entityType.getSimpleName(), property, value));
    }
}
