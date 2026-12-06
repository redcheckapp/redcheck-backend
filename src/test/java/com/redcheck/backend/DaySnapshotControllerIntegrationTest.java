package com.redcheck.backend;

import com.redcheck.backend.controller.DayHistoryController;
import com.redcheck.backend.dto.response.DayHistoryBoundsResponseDTO;
import com.redcheck.backend.dto.response.DayHistoryResponseDTO;
import com.redcheck.backend.dto.response.DaySnapshotPayload;
import com.redcheck.backend.entity.DaySnapshot;
import com.redcheck.backend.entity.Task;
import com.redcheck.backend.security.JwtService;
import com.redcheck.backend.service.DaySnapshotService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DayHistoryController.class)
@DisplayName("Integration Tests - DayHistoryController")
public class DaySnapshotControllerIntegrationTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 3);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DaySnapshotService daySnapshotService;

    @MockitoBean
    private JwtService jwtService;

    private DayHistoryResponseDTO day;

    @BeforeEach
    void setUp() {
        day = DayHistoryResponseDTO.builder()
                .date(DAY)
                .source(DaySnapshot.Source.RECONSTRUCTED)
                .capturedAt(LocalDateTime.of(2026, 12, 6, 10, 0))
                .summary(new DaySnapshotPayload.Summary(2, 1, 0, 1))
                .subjects(List.of(new DaySnapshotPayload.SnapshotSubject(10L, "Maths", false, List.of(
                        new DaySnapshotPayload.SnapshotTask(100L, "Read", null, Task.Priority.HIGH, null,
                                DAY.atTime(18, 0), false, DaySnapshotPayload.TaskStatus.COMPLETED),
                        new DaySnapshotPayload.SnapshotTask(101L, "Essay", null, Task.Priority.MEDIUM,
                                DAY.atTime(9, 0), null, true, DaySnapshotPayload.TaskStatus.OVERDUE)))))
                .build();
    }

    @Nested
    @DisplayName("Endpoint: GET /tasks/history")
    class BoundsTests {

        @Test
        @WithMockUser(username = "user@redcheck.com", roles = "USER")
        @DisplayName("Returns the first and last dates")
        void getBounds_ReturnsDates() throws Exception {
            when(daySnapshotService.getBounds(any()))
                    .thenReturn(new DayHistoryBoundsResponseDTO(DAY.minusDays(30), DAY));

            mockMvc.perform(get("/tasks/history"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.firstDate").value("2026-11-03"))
                    .andExpect(jsonPath("$.lastDate").value("2026-12-03"));
        }

        @Test
        @WithMockUser(username = "user@redcheck.com", roles = "USER")
        @DisplayName("Returns null dates without history")
        void getBounds_WithoutHistory_ReturnsNulls() throws Exception {
            when(daySnapshotService.getBounds(any())).thenReturn(new DayHistoryBoundsResponseDTO(null, null));

            mockMvc.perform(get("/tasks/history"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.firstDate").isEmpty())
                    .andExpect(jsonPath("$.lastDate").isEmpty());
        }
    }

    @Nested
    @DisplayName("Endpoint: GET /tasks/history/{date}")
    class DayTests {

        @Test
        @WithMockUser(username = "user@redcheck.com", roles = "USER")
        @DisplayName("Returns the stored snapshot")
        void getDay_ReturnsSnapshot() throws Exception {
            when(daySnapshotService.getDay(any(), eq(DAY))).thenReturn(Optional.of(day));

            mockMvc.perform(get("/tasks/history/2026-12-03"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.date").value("2026-12-03"))
                    .andExpect(jsonPath("$.source").value("RECONSTRUCTED"))
                    .andExpect(jsonPath("$.summary.total").value(2))
                    .andExpect(jsonPath("$.summary.overdue").value(1))
                    .andExpect(jsonPath("$.subjects[0].name").value("Maths"))
                    .andExpect(jsonPath("$.subjects[0].tasks[0].status").value("COMPLETED"))
                    .andExpect(jsonPath("$.subjects[0].tasks[1].status").value("OVERDUE"))
                    .andExpect(jsonPath("$.subjects[0].tasks[1].recurring").value(true));
        }

        @Test
        @WithMockUser(username = "user@redcheck.com", roles = "USER")
        @DisplayName("Returns 404 when there is no snapshot")
        void getDay_Missing_ReturnsNotFound() throws Exception {
            when(daySnapshotService.getDay(any(), eq(DAY))).thenReturn(Optional.empty());

            mockMvc.perform(get("/tasks/history/2026-12-03"))
                    .andExpect(status().isNotFound());
        }

        @Test
        @WithMockUser(username = "user@redcheck.com", roles = "USER")
        @DisplayName("Returns 400 for a malformed date")
        void getDay_MalformedDate_ReturnsBadRequest() throws Exception {
            mockMvc.perform(get("/tasks/history/not-a-date"))
                    .andExpect(status().isBadRequest());

            verifyNoInteractions(daySnapshotService);
        }
    }

    @Nested
    @DisplayName("Read only: no method but GET")
    class ReadOnlyTests {

        private void expectMethodNotAllowed(MockHttpServletRequestBuilder request) throws Exception {
            mockMvc.perform(request.with(csrf()))
                    .andExpect(status().isMethodNotAllowed());
        }

        @Test
        @WithMockUser(username = "user@redcheck.com", roles = "USER")
        @DisplayName("POST, PUT, PATCH and DELETE on a day get 405")
        void writeMethodsOnDay_AreNotAllowed() throws Exception {
            expectMethodNotAllowed(post("/tasks/history/2026-12-03"));
            expectMethodNotAllowed(put("/tasks/history/2026-12-03"));
            expectMethodNotAllowed(patch("/tasks/history/2026-12-03"));
            expectMethodNotAllowed(delete("/tasks/history/2026-12-03"));

            verifyNoInteractions(daySnapshotService);
        }

        @Test
        @WithMockUser(username = "user@redcheck.com", roles = "USER")
        @DisplayName("POST, PUT, PATCH and DELETE on the bounds get 405")
        void writeMethodsOnBounds_AreNotAllowed() throws Exception {
            expectMethodNotAllowed(post("/tasks/history"));
            expectMethodNotAllowed(put("/tasks/history"));
            expectMethodNotAllowed(patch("/tasks/history"));
            expectMethodNotAllowed(delete("/tasks/history"));

            verifyNoInteractions(daySnapshotService);
        }
    }
}
