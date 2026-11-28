package com.smartschedule.backend.common.exception;

/**
 * Thrown when a Supabase Storage operation fails due to configuration errors,
 * connectivity issues, or unexpected HTTP responses from the Storage API.
 *
 * <p>Mapped to HTTP 503 Service Unavailable by {@link GlobalExceptionHandler}
 * so callers receive a clear, structured error instead of a generic 500.</p>
 */
public class StorageException extends RuntimeException {

    public StorageException(String message) {
        super(message);
    }

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
