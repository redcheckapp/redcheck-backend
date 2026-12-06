package com.redcheck.backend.exception;

public class NoteNotFoundException extends ResourceNotFoundException {

    public NoteNotFoundException(Long id) {
        super("Note", "Note with id '" + id + "' not found");
    }
}
