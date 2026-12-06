package com.redcheck.backend.exception;

public class RecurringCalendarEventNotFoundException extends ResourceNotFoundException {

    public RecurringCalendarEventNotFoundException(Long id) {
        super("Recurring calendar event", "Recurring calendar event with id '" + id + "' not found");
    }
}
