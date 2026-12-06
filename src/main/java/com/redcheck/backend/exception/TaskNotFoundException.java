package com.redcheck.backend.exception;

public class TaskNotFoundException extends ResourceNotFoundException {

    public TaskNotFoundException(Long id) {
        super("Task", "Task with id '" + id + "' not found");
    }
}