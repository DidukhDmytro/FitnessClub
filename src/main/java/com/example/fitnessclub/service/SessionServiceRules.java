package com.example.fitnessclub.service;

import com.example.fitnessclub.domain.ClassSession;
import com.example.fitnessclub.domain.enumerate.SessionStatus;
import com.example.fitnessclub.exception.InvalidStateTransitionException;
import com.example.fitnessclub.exception.ServiceMessages;
import lombok.experimental.UtilityClass;

@UtilityClass
class SessionServiceRules {

    static void requireScheduled(ClassSession session) {
        if (session.getStatus() != SessionStatus.SCHEDULED) {
            throw new InvalidStateTransitionException(
                    ServiceMessages.SESSION_TRANSITION_NOT_ALLOWED.formatted(session.getId(), session.getStatus())
            );
        }
    }
}
