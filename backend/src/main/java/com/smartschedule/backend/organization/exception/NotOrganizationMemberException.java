package com.smartschedule.backend.organization.exception;

public class NotOrganizationMemberException extends RuntimeException {
    public NotOrganizationMemberException(String message) {
        super(message);
    }
}
