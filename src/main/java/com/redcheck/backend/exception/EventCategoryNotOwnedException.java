package com.redcheck.backend.exception;

public class EventCategoryNotOwnedException extends ResourceNotFoundException {

    public EventCategoryNotOwnedException() {
        super("Event category", "You don't have permission to modify this event category");
    }
}
