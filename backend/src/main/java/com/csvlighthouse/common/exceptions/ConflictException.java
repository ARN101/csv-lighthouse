package com.csvlighthouse.common.exceptions;

import org.springframework.http.HttpStatus;

public class ConflictException extends ApiException {
    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }

    /** Used for row version conflicts: carries the current server copy of the row. */
    public ConflictException(String message, Object current) {
        super(HttpStatus.CONFLICT, message, current);
    }
}
