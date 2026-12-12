package com.example.fitnessclub.exception;

public class EntityNotFoundException extends DomainException {

    public EntityNotFoundException(Class<?> entityType, Object identifier) {
        super(DomainMessages.ENTITY_NOT_FOUND.formatted(entityType.getSimpleName(), identifier));
    }
}
