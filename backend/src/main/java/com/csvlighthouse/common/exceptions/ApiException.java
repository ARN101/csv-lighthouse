package com.csvlighthouse.common.exceptions;

import org.springframework.http.HttpStatus;

/** Base class for every error we raise on purpose. GlobalExceptionHandler turns it into JSON. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final transient Object current;

    public ApiException(HttpStatus status, String message) {
        this(status, message, null);
    }

    public ApiException(HttpStatus status, String message, Object current) {
        super(message);
        this.status = status;
        this.current = current;
    }

    public HttpStatus getStatus() { return status; }

    /** Optional payload (the current row on a 409). */
    public Object getCurrent() { return current; }
}
