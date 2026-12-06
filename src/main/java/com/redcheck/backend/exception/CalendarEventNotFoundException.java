package com.redcheck.backend.exception;

public class CalendarEventNotFoundException extends ResourceNotFoundException {

    public CalendarEventNotFoundException(Long id) {
        super("Calendar event", "Calendar event with id '" + id + "' not found");
    }
}
