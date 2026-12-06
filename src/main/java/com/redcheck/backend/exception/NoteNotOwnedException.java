package com.redcheck.backend.exception;

public class NoteNotOwnedException extends ResourceNotFoundException {

    public NoteNotOwnedException() {
        super("Note", "You don't have permission to modify this note");
    }
}
