package com.redcheck.backend.exception;

public class TaskNotOwnedException extends ResourceNotFoundException {

    public TaskNotOwnedException() {
        super("Task", "You don't have permission to modify this task");
    }
}