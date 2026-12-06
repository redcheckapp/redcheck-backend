package com.redcheck.backend.exception;

public class RecurringCalendarEventNotOwnedException extends ResourceNotFoundException {

    public RecurringCalendarEventNotOwnedException() {
        super("Recurring calendar event", "You don't have permission to modify this recurring calendar event");
    }
}
