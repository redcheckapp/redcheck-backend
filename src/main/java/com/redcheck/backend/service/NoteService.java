package com.redcheck.backend.service;

import com.redcheck.backend.dto.request.NoteRequestDTO;
import com.redcheck.backend.dto.response.NoteResponseDTO;
import com.redcheck.backend.entity.Note;
import com.redcheck.backend.entity.User;
import com.redcheck.backend.exception.NoteNotFoundException;
import com.redcheck.backend.exception.NoteNotOwnedException;
import com.redcheck.backend.repository.NoteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class NoteService {

    private final NoteRepository noteRepository;

    // Most recently updated first.
    public List<NoteResponseDTO> getNotes(User currentUser) {
        return noteRepository.findAllByUser_IdOrderByUpdatedAtDesc(currentUser.getId())
                .stream()
                .map(this::toResponseDTO)
                .toList();
    }

    @Transactional
    public NoteResponseDTO createNote(NoteRequestDTO requestDTO, User currentUser) {
        String content = validContent(requestDTO);
        LocalDateTime now = LocalDateTime.now();

        Note note = Note.builder()
                .content(content)
                .createdAt(now)
                .updatedAt(now)
                .user(currentUser)
                .build();

        noteRepository.save(note);
        return toResponseDTO(note);
    }

    @Transactional
    public NoteResponseDTO updateNote(Long noteId, NoteRequestDTO requestDTO, User currentUser) {
        String content = validContent(requestDTO);
        Note note = getOwnedNote(noteId, currentUser);

        note.setContent(content);
        note.setUpdatedAt(LocalDateTime.now());

        noteRepository.save(note);
        return toResponseDTO(note);
    }

    @Transactional
    public void deleteNote(Long noteId, User currentUser) {
        Note note = getOwnedNote(noteId, currentUser);
        noteRepository.delete(note);
    }

    // --- Auxiliary methods ---

    // The controller's @Valid already rejects these with a 400; this guard
    // keeps the rule in the service too, for any caller that skips @Valid.
    private String validContent(NoteRequestDTO requestDTO) {
        String content = requestDTO == null ? null : requestDTO.content();
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("Content is required");
        }
        if (content.length() > Note.MAX_CONTENT_LENGTH) {
            throw new IllegalArgumentException("Content must not exceed " + Note.MAX_CONTENT_LENGTH + " characters");
        }
        return content;
    }

    private Note getOwnedNote(Long noteId, User currentUser) {
        Note note = noteRepository.findById(noteId)
                .orElseThrow(() -> new NoteNotFoundException(noteId));

        if (!note.getUser().getId().equals(currentUser.getId())) {
            throw new NoteNotOwnedException();
        }

        return note;
    }

    private NoteResponseDTO toResponseDTO(Note note) {
        return NoteResponseDTO.builder()
                .id(note.getId())
                .content(note.getContent())
                .createdAt(note.getCreatedAt())
                .updatedAt(note.getUpdatedAt())
                .build();
    }
}
