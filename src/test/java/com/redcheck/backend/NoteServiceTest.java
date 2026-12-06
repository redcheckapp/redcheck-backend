package com.redcheck.backend;

import com.redcheck.backend.dto.request.NoteRequestDTO;
import com.redcheck.backend.dto.response.NoteResponseDTO;
import com.redcheck.backend.entity.Note;
import com.redcheck.backend.entity.User;
import com.redcheck.backend.exception.NoteNotFoundException;
import com.redcheck.backend.exception.NoteNotOwnedException;
import com.redcheck.backend.repository.NoteRepository;
import com.redcheck.backend.service.NoteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Unitary Tests - NoteService")
class NoteServiceTest {

    @Mock
    private NoteRepository noteRepository;

    @InjectMocks
    private NoteService noteService;

    private User user;
    private User hacker;
    private Note olderNote;
    private Note newerNote;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .username("user")
                .email("user@redcheck.com")
                .password("redcheckUser")
                .build();
        user.setId(1L);

        hacker = User.builder()
                .username("hacker")
                .email("hacker@redcheck.com")
                .password("redcheckHacker")
                .build();
        hacker.setId(2L);

        LocalDateTime base = LocalDateTime.of(2026, 12, 1, 10, 0);

        olderNote = Note.builder()
                .id(10L)
                .content("older")
                .createdAt(base)
                .updatedAt(base)
                .user(user)
                .build();

        newerNote = Note.builder()
                .id(11L)
                .content("newer")
                .createdAt(base)
                .updatedAt(base.plusDays(1))
                .user(user)
                .build();
    }

    private static NoteRequestDTO request(String content) {
        return NoteRequestDTO.builder().content(content).build();
    }

    @Nested
    @DisplayName("Method: getNotes")
    class GetNotesTests {

        @Test
        @DisplayName("Returns only the caller's notes, most recently updated first")
        void getNotes_ShouldReturnCallerNotesInUpdatedOrder() {
            when(noteRepository.findAllByUser_IdOrderByUpdatedAtDesc(user.getId()))
                    .thenReturn(List.of(newerNote, olderNote));

            List<NoteResponseDTO> result = noteService.getNotes(user);

            assertEquals(List.of(11L, 10L), result.stream().map(NoteResponseDTO::id).toList());
            verify(noteRepository).findAllByUser_IdOrderByUpdatedAtDesc(user.getId());
            verify(noteRepository, never()).findAll();
        }
    }

    @Nested
    @DisplayName("Method: createNote")
    class CreateNoteTests {

        @Test
        @DisplayName("Saves a note owned by the caller with both timestamps set")
        void createNote_ShouldSaveOwnedNote() {
            NoteResponseDTO result = noteService.createNote(request("Algebra III and Stochastics"), user);

            ArgumentCaptor<Note> captor = ArgumentCaptor.forClass(Note.class);
            verify(noteRepository).save(captor.capture());
            Note saved = captor.getValue();

            assertEquals("Algebra III and Stochastics", saved.getContent());
            assertSame(user, saved.getUser());
            assertNotNull(saved.getCreatedAt());
            assertEquals(saved.getCreatedAt(), saved.getUpdatedAt());
            assertEquals("Algebra III and Stochastics", result.content());
        }

        @Test
        @DisplayName("Refuses blank content")
        void createNote_WhenBlank_ShouldThrow() {
            assertThrows(IllegalArgumentException.class, () -> noteService.createNote(request("   "), user));
            assertThrows(IllegalArgumentException.class, () -> noteService.createNote(request(null), user));
            verify(noteRepository, never()).save(any());
        }

        @Test
        @DisplayName("Refuses content over 5000 characters and accepts exactly 5000")
        void createNote_WhenTooLong_ShouldThrow() {
            String tooLong = "a".repeat(Note.MAX_CONTENT_LENGTH + 1);
            assertThrows(IllegalArgumentException.class, () -> noteService.createNote(request(tooLong), user));
            verify(noteRepository, never()).save(any());

            String atLimit = "a".repeat(Note.MAX_CONTENT_LENGTH);
            assertEquals(atLimit, noteService.createNote(request(atLimit), user).content());
        }
    }

    @Nested
    @DisplayName("Method: updateNote")
    class UpdateNoteTests {

        @Test
        @DisplayName("Replaces the content and bumps updatedAt")
        void updateNote_ShouldReplaceContentAndBumpUpdatedAt() {
            when(noteRepository.findById(10L)).thenReturn(Optional.of(olderNote));
            LocalDateTime before = olderNote.getUpdatedAt();

            NoteResponseDTO result = noteService.updateNote(10L, request("edited"), user);

            assertEquals("edited", result.content());
            assertTrue(result.updatedAt().isAfter(before));
            assertEquals(before, result.createdAt());
            verify(noteRepository).save(olderNote);
        }

        @Test
        @DisplayName("Refuses another user's note")
        void updateNote_WhenNotOwned_ShouldThrow() {
            when(noteRepository.findById(10L)).thenReturn(Optional.of(olderNote));

            assertThrows(NoteNotOwnedException.class, () -> noteService.updateNote(10L, request("mine now"), hacker));
            assertEquals("older", olderNote.getContent());
            verify(noteRepository, never()).save(any());
        }

        @Test
        @DisplayName("Refuses a note that does not exist")
        void updateNote_WhenMissing_ShouldThrow() {
            when(noteRepository.findById(99L)).thenReturn(Optional.empty());

            assertThrows(NoteNotFoundException.class, () -> noteService.updateNote(99L, request("x"), user));
        }

        @Test
        @DisplayName("Refuses blank content before looking the note up")
        void updateNote_WhenBlank_ShouldThrow() {
            assertThrows(IllegalArgumentException.class, () -> noteService.updateNote(10L, request(""), user));
            verifyNoInteractions(noteRepository);
        }
    }

    @Nested
    @DisplayName("Method: deleteNote")
    class DeleteNoteTests {

        @Test
        @DisplayName("Deletes the caller's note")
        void deleteNote_ShouldDelete() {
            when(noteRepository.findById(10L)).thenReturn(Optional.of(olderNote));

            noteService.deleteNote(10L, user);

            verify(noteRepository).delete(olderNote);
        }

        @Test
        @DisplayName("Refuses another user's note")
        void deleteNote_WhenNotOwned_ShouldThrow() {
            when(noteRepository.findById(10L)).thenReturn(Optional.of(olderNote));

            assertThrows(NoteNotOwnedException.class, () -> noteService.deleteNote(10L, hacker));
            verify(noteRepository, never()).delete(any(Note.class));
        }
    }
}
