package com.example.fitnessclub.web.error;

import com.example.fitnessclub.exception.ApiMessages;

public class InvalidPaginationException extends RuntimeException {

    public InvalidPaginationException() {
        super(ApiMessages.INVALID_PAGINATION);
    }
}
