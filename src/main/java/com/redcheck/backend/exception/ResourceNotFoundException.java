package com.redcheck.backend.exception;

/**
 * Parent of every "not found" and "not owned" exception. GlobalExceptionHandler
 * answers both with the same 404 body ("Task not found"), built from the
 * resource name only, so a caller can't tell another user's resource from one
 * that doesn't exist. The message stays specific for logs.
 */
public abstract class ResourceNotFoundException extends RuntimeException {

    private final String resource;

    protected ResourceNotFoundException(String resource, String message) {
        super(message);
        this.resource = resource;
    }

    public String getResource() {
        return resource;
    }
}
