package com.redcheck.backend.exception;

public class RecurringTaskNotFoundException extends ResourceNotFoundException {

    public RecurringTaskNotFoundException(Long id) {
        super("Recurring task", "Recurring task with id '" + id + "' not found");
    }
}