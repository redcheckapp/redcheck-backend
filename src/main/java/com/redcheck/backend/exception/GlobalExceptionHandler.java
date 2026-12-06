package com.redcheck.backend.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

/**
 * Turns domain exceptions into RFC 9457 ProblemDetail responses.
 *
 * There is deliberately no catch-all for Exception: Spring Security handles
 * AuthenticationException (e.g. a wrong password at /auth/login) after it
 * leaves the controller, and a catch-all here would turn that into a 500.
 * Anything not listed falls through to Spring Boot's default error response,
 * which doesn't include the exception message.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    public record FieldErrorDetail(String field, String message) {}

    // Not found and not owned share one body, so a caller can't learn that
    // another user's resource exists.
    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ex.getResource() + " not found");
    }

    @ExceptionHandler({SubjectAlreadyExistsException.class, UserAlreadyExistsException.class})
    public ProblemDetail handleAlreadyExists(RuntimeException ex) {
        return problem(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(DemoAccountRestrictedException.class)
    public ProblemDetail handleDemoAccount(DemoAccountRestrictedException ex) {
        return problem(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        return problem(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail handleIllegalState(IllegalStateException ex) {
        return problem(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        List<FieldErrorDetail> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldErrorDetail(error.getField(), error.getDefaultMessage()))
                .toList();
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Request validation failed");
        problem.setProperty("fieldErrors", fieldErrors);
        return problem;
    }

    private static ProblemDetail problem(HttpStatus status, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        return problem;
    }
}
