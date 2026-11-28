package com.smartschedule.backend.common.exception;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Resource Not Found");
        problem.setType(URI.create("https://smartschedule.com/errors/not-found"));
        problem.setProperty("timestamp", Instant.now(clock));
        return problem;
    }

    @ExceptionHandler(com.smartschedule.backend.booking.exception.BookingConflictException.class)
    public ProblemDetail handleBookingConflict(com.smartschedule.backend.booking.exception.BookingConflictException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Booking Conflict");
        problem.setType(URI.create("https://smartschedule.com/errors/conflict"));
        problem.setProperty("timestamp", Instant.now(clock));
        return problem;
    }

    @ExceptionHandler(com.smartschedule.backend.identity.exception.IdentityConflictException.class)
    public ProblemDetail handleIdentityConflict(com.smartschedule.backend.identity.exception.IdentityConflictException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Identity Conflict");
        problem.setType(URI.create("https://smartschedule.com/errors/conflict"));
        problem.setProperty("timestamp", Instant.now(clock));
        return problem;
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ProblemDetail handleBusinessRule(BusinessRuleException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle("Business Rule Violation");
        problem.setType(URI.create("https://smartschedule.com/errors/unprocessable-entity"));
        problem.setProperty("timestamp", Instant.now(clock));
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed for request content");
        problem.setTitle("Bad Request");
        problem.setType(URI.create("https://smartschedule.com/errors/bad-request"));
        problem.setProperty("timestamp", Instant.now(clock));

        var invalidParams = ex.getBindingResult().getFieldErrors().stream()
            .map(this::mapFieldError)
            .toList();
        problem.setProperty("invalidParams", invalidParams);

        return problem;
    }

    @ExceptionHandler(com.smartschedule.backend.organization.exception.NotOrganizationMemberException.class)
    public ProblemDetail handleNotOrganizationMember(com.smartschedule.backend.organization.exception.NotOrganizationMemberException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Resource not found");
        problem.setTitle("Resource Not Found");
        problem.setType(URI.create("https://smartschedule.com/errors/not-found"));
        problem.setProperty("timestamp", Instant.now(clock));
        return problem;
    }

    @ExceptionHandler(com.smartschedule.backend.organization.exception.MembershipNotFoundException.class)
    public ProblemDetail handleMembershipNotFound(com.smartschedule.backend.organization.exception.MembershipNotFoundException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Resource Not Found");
        problem.setType(URI.create("https://smartschedule.com/errors/not-found"));
        problem.setProperty("timestamp", Instant.now(clock));
        return problem;
    }

    @ExceptionHandler(com.smartschedule.backend.organization.exception.SlugAlreadyTakenException.class)
    public ProblemDetail handleSlugAlreadyTaken(com.smartschedule.backend.organization.exception.SlugAlreadyTakenException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Slug Conflict");
        problem.setType(URI.create("https://smartschedule.com/errors/conflict"));
        problem.setProperty("timestamp", Instant.now(clock));
        return problem;
    }

    @ExceptionHandler(com.smartschedule.backend.common.exception.StorageException.class)
    public ProblemDetail handleStorageException(com.smartschedule.backend.common.exception.StorageException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
        problem.setTitle("Storage Service Unavailable");
        problem.setType(URI.create("https://smartschedule.com/errors/storage-unavailable"));
        problem.setProperty("timestamp", Instant.now(clock));
        return problem;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "An unexpected error occurred while processing the request"
        );
        problem.setTitle("Internal Server Error");
        problem.setType(URI.create("https://smartschedule.com/errors/internal-error"));
        problem.setProperty("timestamp", Instant.now(clock));
        return problem;
    }

    private InvalidParam mapFieldError(FieldError fieldError) {
        return new InvalidParam(fieldError.getField(), fieldError.getDefaultMessage());
    }

    public record InvalidParam(String field, String reason) {}
}
