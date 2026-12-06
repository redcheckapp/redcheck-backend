package com.redcheck.backend.exception;

public class NotificationNotFoundException extends ResourceNotFoundException {

    public NotificationNotFoundException(Long id) {
        super("Notification", "Notification with id '" + id + "' not found");
    }
}
