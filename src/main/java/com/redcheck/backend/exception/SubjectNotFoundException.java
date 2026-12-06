package com.redcheck.backend.exception;

public class SubjectNotFoundException extends ResourceNotFoundException {

    public SubjectNotFoundException(Long id) {
        super("Subject", "Subject with id '" + id + "' not found");
    }
}