package com.smartschedule.backend.organization.exception;

public class SlugAlreadyTakenException extends RuntimeException {
    public SlugAlreadyTakenException(String message) {
        super(message);
    }
}
