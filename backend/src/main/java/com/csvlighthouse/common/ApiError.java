package com.csvlighthouse.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/** The one JSON error shape used by every endpoint. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(int status, String error, String message, String path, Instant timestamp, Object current) {

    public static Builder builder() {
        return new Builder();
    }

    /** Builder pattern: readable creation of an object with many fields. */
    public static class Builder {
        private int status;
        private String error;
        private String message;
        private String path;
        private Object current;

        public Builder status(int status) { this.status = status; return this; }
        public Builder error(String error) { this.error = error; return this; }
        public Builder message(String message) { this.message = message; return this; }
        public Builder path(String path) { this.path = path; return this; }
        public Builder current(Object current) { this.current = current; return this; }

        public ApiError build() {
            return new ApiError(status, error, message, path, Instant.now(), current);
        }
    }
}
