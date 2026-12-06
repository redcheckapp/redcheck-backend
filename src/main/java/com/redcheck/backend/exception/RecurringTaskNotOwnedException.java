package com.redcheck.backend.exception;

public class RecurringTaskNotOwnedException extends ResourceNotFoundException {

    public RecurringTaskNotOwnedException() {
        super("Recurring task", "You don't have permission to modify this recurring task");
    }
}