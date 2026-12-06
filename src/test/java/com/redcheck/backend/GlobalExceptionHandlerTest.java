package com.redcheck.backend;

import com.redcheck.backend.controller.AuthController;
import com.redcheck.backend.controller.NoteController;
import com.redcheck.backend.controller.SubjectController;
import com.redcheck.backend.controller.TaskController;
import com.redcheck.backend.dto.request.NoteRequestDTO;
import com.redcheck.backend.dto.request.RegisterRequestDTO;
import com.redcheck.backend.dto.request.SubjectRequestDTO;
import com.redcheck.backend.dto.request.TaskRequestDTO;
import com.redcheck.backend.exception.DemoAccountRestrictedException;
import com.redcheck.backend.exception.SubjectAlreadyExistsException;
import com.redcheck.backend.exception.TaskNotFoundException;
import com.redcheck.backend.exception.TaskNotOwnedException;
import com.redcheck.backend.exception.UserAlreadyExistsException;
import com.redcheck.backend.security.JwtService;
import com.redcheck.backend.service.AuthService;
import com.redcheck.backend.service.NoteService;
import com.redcheck.backend.service.PasswordResetService;
import com.redcheck.backend.service.SubjectService;
import com.redcheck.backend.service.TaskService;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({TaskController.class, SubjectController.class, NoteController.class, AuthController.class})
@DisplayName("GlobalExceptionHandler")
@WithMockUser(username = "user@redcheck.com", roles = "USER")
public class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private TaskService taskService;

    @MockitoBean
    private SubjectService subjectService;

    @MockitoBean
    private NoteService noteService;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private PasswordResetService passwordResetService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    @DisplayName("Not found returns 404 with the resource name")
    void notFound_Returns404() throws Exception {
        when(taskService.getAllTask(any(), eq(10L), any(), any(), any()))
                .thenThrow(new TaskNotFoundException(99L));

        mockMvc.perform(get("/subjects/10/tasks"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").value("Task not found"));
    }

    @Test
    @DisplayName("Not owned returns the same 404 body as not found")
    void notOwned_ReturnsSameBodyAsNotFound() throws Exception {
        doThrow(new TaskNotOwnedException()).when(taskService).deleteTask(eq(10L), eq(5L), any());

        mockMvc.perform(delete("/subjects/10/tasks/5").with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Task not found"));
    }

    @Test
    @DisplayName("Subject already exists returns 409")
    void subjectAlreadyExists_Returns409() throws Exception {
        when(subjectService.createSubject(any(), any()))
                .thenThrow(new SubjectAlreadyExistsException("Maths"));

        mockMvc.perform(post("/subjects")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubjectRequestDTO("Maths", null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Subject 'Maths' already exists"));
    }

    @Test
    @DisplayName("Registering a taken email returns 409")
    void userAlreadyExists_Returns409() throws Exception {
        when(authService.register(any()))
                .thenThrow(new UserAlreadyExistsException("Email already registered"));

        mockMvc.perform(post("/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequestDTO("ana", "ana@example.com", "password123"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Email already registered"));
    }

    @Test
    @DisplayName("Demo account restriction returns 403")
    void demoAccount_Returns403() throws Exception {
        doThrow(new DemoAccountRestrictedException()).when(noteService).deleteNote(eq(3L), any());

        mockMvc.perform(delete("/notes/3").with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("This action is not available for the demo account"));
    }

    @Test
    @DisplayName("IllegalArgumentException returns 400 with its message")
    void illegalArgument_Returns400() throws Exception {
        when(noteService.createNote(any(), any()))
                .thenThrow(new IllegalArgumentException("Content must not exceed 5000 characters"));

        mockMvc.perform(post("/notes")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new NoteRequestDTO("Some note"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Content must not exceed 5000 characters"));
    }

    @Test
    @DisplayName("IllegalStateException returns 409 with its message")
    void illegalState_Returns409() throws Exception {
        doThrow(new IllegalStateException("The task must be in the recycle bin in order to be deleted"))
                .when(taskService).hardDeleteTask(eq(10L), eq(5L), any());

        mockMvc.perform(delete("/subjects/10/tasks/5/force").with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The task must be in the recycle bin in order to be deleted"));
    }

    @Test
    @DisplayName("Bean validation errors return 400 with fieldErrors")
    void validation_Returns400WithFieldErrors() throws Exception {
        TaskRequestDTO invalid = TaskRequestDTO.builder().title("").build();

        mockMvc.perform(post("/subjects/10/tasks")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Request validation failed"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("title"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("Title is required"));
    }

    @Test
    @DisplayName("Unlisted exceptions are not handled here, so Spring Boot's default 500 applies")
    void unlistedException_IsNotHandled() {
        when(taskService.getAllTask(any(), eq(10L), any(), any(), any()))
                .thenThrow(new RuntimeException("internal detail that must not leak"));

        assertThrows(ServletException.class, () -> mockMvc.perform(get("/subjects/10/tasks")));
    }
}
