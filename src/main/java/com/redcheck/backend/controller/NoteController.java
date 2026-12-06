package com.redcheck.backend.controller;

import com.redcheck.backend.dto.request.NoteRequestDTO;
import com.redcheck.backend.dto.response.NoteResponseDTO;
import com.redcheck.backend.entity.User;
import com.redcheck.backend.service.NoteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Top-level, own domain: a note belongs directly to the user, like
// CalendarEvent.
@RestController
@RequestMapping("/notes")
@RequiredArgsConstructor
@CrossOrigin(origins = "${app.cors.allowed-origins}")
public class NoteController {

    private final NoteService noteService;

    @GetMapping
    public ResponseEntity<List<NoteResponseDTO>> getAll(@AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(noteService.getNotes(currentUser));
    }

    @PostMapping
    public ResponseEntity<NoteResponseDTO> create(
            @Valid @RequestBody NoteRequestDTO requestDTO,
            @AuthenticationPrincipal User currentUser) {

        NoteResponseDTO response = noteService.createNote(requestDTO, currentUser);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{noteId}")
    public ResponseEntity<NoteResponseDTO> update(
            @PathVariable Long noteId,
            @Valid @RequestBody NoteRequestDTO requestDTO,
            @AuthenticationPrincipal User currentUser) {

        return ResponseEntity.ok(noteService.updateNote(noteId, requestDTO, currentUser));
    }

    @DeleteMapping("/{noteId}")
    public ResponseEntity<Void> delete(
            @PathVariable Long noteId,
            @AuthenticationPrincipal User currentUser) {

        noteService.deleteNote(noteId, currentUser);
        return ResponseEntity.noContent().build();
    }
}
