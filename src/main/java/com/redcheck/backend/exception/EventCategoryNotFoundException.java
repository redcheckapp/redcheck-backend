package com.redcheck.backend.exception;

public class EventCategoryNotFoundException extends ResourceNotFoundException {

    public EventCategoryNotFoundException(Long id) {
        super("Event category", "Event category with id '" + id + "' not found");
    }
}
