package com.redcheck.backend.exception;

public class FeedbackNotFoundException extends ResourceNotFoundException {

    public FeedbackNotFoundException(Long id) {
        super("Feedback", "Feedback with id '" + id + "' not found");
    }
}
