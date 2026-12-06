package com.redcheck.backend.exception;

public class NoteNotOwnedException extends RuntimeException {

    public NoteNotOwnedException() {
        super("You don't have permission to modify this note");
    }
}
