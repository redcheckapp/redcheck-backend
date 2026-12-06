package com.redcheck.backend.exception;

// Registration with an email or username that is already taken. Mapped to 409
// by GlobalExceptionHandler.
public class UserAlreadyExistsException extends RuntimeException {

    public UserAlreadyExistsException(String message) {
        super(message);
    }
}
