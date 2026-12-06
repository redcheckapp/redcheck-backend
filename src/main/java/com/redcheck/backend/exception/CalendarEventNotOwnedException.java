package com.redcheck.backend.exception;

public class CalendarEventNotOwnedException extends ResourceNotFoundException {

    public CalendarEventNotOwnedException() {
        super("Calendar event", "You don't have permission to modify this calendar event");
    }
}
