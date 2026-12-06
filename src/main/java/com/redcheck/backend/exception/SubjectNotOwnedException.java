package com.redcheck.backend.exception;

public class SubjectNotOwnedException extends ResourceNotFoundException {

    public SubjectNotOwnedException() {
        super("Subject", "You don't have permission to modify this subject");
    }
}